/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import io.github.jvmmw.actor.ActorStats;
import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.actor.CreatureCast;
import io.github.jvmmw.actor.EnemyThrowRules;
import io.github.jvmmw.actor.FleeRules;
import io.github.jvmmw.actor.GearWearRules;
import io.github.jvmmw.actor.KnockdownRules;
import io.github.jvmmw.actor.EffectInstances;
import io.github.jvmmw.actor.ActivatePackageRules;
import io.github.jvmmw.actor.PlayerBodyRules;
import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.actor.SpentProjectileRules;
import io.github.jvmmw.actor.SwingTimingRules;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.actor.Spells;
import io.github.jvmmw.debug.DebugVars;
import io.github.jvmmw.debug.PerfTrace;
import io.github.jvmmw.debug.ProbeContent;
import io.github.jvmmw.esm.AiPackage;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.BarterRules;
import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.DiseaseRules;
import io.github.jvmmw.esm.DeviatingPeriodicTimer;
import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmLevi;
import io.github.jvmmw.esm.EsmLevc;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmPartRef;
import io.github.jvmmw.esm.EsmRace;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.ItemInstance;
import io.github.jvmmw.esm.ItemStoreFill;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.MovementRules;
import io.github.jvmmw.esm.PathgridGraph;
import io.github.jvmmw.esm.UseRules;
import io.github.jvmmw.esm.SwimRules;
import io.github.jvmmw.esm.WaterRules;
import io.github.jvmmw.nif.KfFile;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiKeyframeData;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;
import io.github.jvmmw.save.MerchantSection;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * An NPC as a dressed skeleton (head, hair, clothes on base_anim), not the
 * mesh listed on the NPC record. Faces the yaw of the placement, scaled by
 * race. Idle animation moves the bones, then the skin is rebuilt on the CPU.
 * The front package, when it is wander and its distance is greater than 0,
 * walks them around spawn. A front travel walks to that point when it is
 * within 7168, then the package ends; a farther point leaves them standing.
 * A front follow walks toward that person when farther than 256 and stands
 * when closer. A front escort leads the follower to a point, and waits with
 * idle3 when they lag. Activate in front leaves them standing. A front wander
 * with a duration above 0 ends after that many Clear hours (0 does not).
 * While they stand, idle2–idle9 can play; walking still uses walkforward.
 * When the cell has a usable pathgrid they follow its edges (the F5 spheres); otherwise they
 * follow the F6 carpet around shacks when Detour has a path, or a straight
 * line if the mesh is still loading. While they move the same .kf plays
 * walkforward, then idle again when they stop. They turn toward the next
 * point instead of snapping yaw. Walk clips shove Bip01 (or root bone)
 * forward — we zero that XY so the loop does not yank them back each
 * stride. Creatures use the same tick with their own mesh. Feet sit on
 * Bullet land, docks, and interior floors. They still walk through shacks.
 * People in view are skinned every frame when they are near the camera,
 * and less often when they are far. People outside the camera keep walking
 * but keep the last pose until they step into view. A few floor rays and
 * new paths run each frame; a walk that already has a path keeps stepping.
 */
public final class NpcMannequin {
    public static final int PRT_COUNT = 27;
    public static final int PRT_HEAD = 0;
    public static final int PRT_HAIR = 1;
    public static final int PRT_NECK = 2;
    public static final int PRT_CUIRASS = 3;
    public static final int PRT_GROIN = 4;
    public static final int PRT_SKIRT = 5;
    public static final int PRT_RHAND = 6;
    public static final int PRT_LHAND = 7;
    public static final int PRT_RWRIST = 8;
    public static final int PRT_LWRIST = 9;
    public static final int PRT_SHIELD = 10;
    public static final int PRT_RFOREARM = 11;
    public static final int PRT_LFOREARM = 12;
    public static final int PRT_RUPPERARM = 13;
    public static final int PRT_LUPPERARM = 14;
    public static final int PRT_RFOOT = 15;
    public static final int PRT_LFOOT = 16;
    public static final int PRT_RANKLE = 17;
    public static final int PRT_LANKLE = 18;
    public static final int PRT_RKNEE = 19;
    public static final int PRT_LKNEE = 20;
    public static final int PRT_RLEG = 21;
    public static final int PRT_LLEG = 22;
    public static final int PRT_RPAULDRON = 23;
    public static final int PRT_LPAULDRON = 24;
    public static final int PRT_WEAPON = 25;
    public static final int PRT_TAIL = 26;

    public static final int SLOT_HELMET = 0;
    public static final int SLOT_CUIRASS = 1;
    public static final int SLOT_GREAVES = 2;
    public static final int SLOT_LEFT_PAULDRON = 3;
    public static final int SLOT_RIGHT_PAULDRON = 4;
    public static final int SLOT_LEFT_GAUNTLET = 5;
    public static final int SLOT_RIGHT_GAUNTLET = 6;
    public static final int SLOT_BOOTS = 7;
    public static final int SLOT_SHIRT = 8;
    public static final int SLOT_PANTS = 9;
    public static final int SLOT_SKIRT = 10;
    public static final int SLOT_ROBE = 11;
    public static final int SLOT_SHIELD = 12;
    public static final int SLOTS = 19;

    private static final String[] PART_BONE = {
        "Head", "Head", "Neck", "Chest", "Groin", "Groin",
        "Right Hand", "Left Hand", "Right Wrist", "Left Wrist", "Shield Bone",
        "Right Forearm", "Left Forearm", "Right Upper Arm", "Left Upper Arm",
        "Right Foot", "Left Foot", "Right Ankle", "Left Ankle",
        "Right Knee", "Left Knee", "Right Upper Leg", "Left Upper Leg",
        "Right Clavicle", "Left Clavicle", "Weapon Bone", "Tail"
    };

    private static final int[][] SLOT_LIST = {
        {SLOT_ROBE, 11}, {SLOT_SKIRT, 3}, {SLOT_HELMET, 0}, {SLOT_CUIRASS, 0},
        {SLOT_GREAVES, 0}, {SLOT_LEFT_PAULDRON, 0}, {SLOT_RIGHT_PAULDRON, 0}, {SLOT_BOOTS, 0},
        {SLOT_LEFT_GAUNTLET, 0}, {SLOT_RIGHT_GAUNTLET, 0}, {SLOT_SHIRT, 0}, {SLOT_PANTS, 0},
        {SLOT_SHIELD, 0}
    };

    private static final int[] ROBE_RESERVE = {
        PRT_GROIN, PRT_SKIRT, PRT_RLEG, PRT_LLEG, PRT_RUPPERARM, PRT_LUPPERARM,
        PRT_RKNEE, PRT_LKNEE, PRT_RFOREARM, PRT_LFOREARM, PRT_CUIRASS
    };

    private static final int[][] SKIN_MAP = {
        {EsmBodyPart.MP_NECK, PRT_NECK},
        {EsmBodyPart.MP_CHEST, PRT_CUIRASS},
        {EsmBodyPart.MP_GROIN, PRT_GROIN},
        {EsmBodyPart.MP_HAND, PRT_RHAND}, {EsmBodyPart.MP_HAND, PRT_LHAND},
        {EsmBodyPart.MP_WRIST, PRT_RWRIST}, {EsmBodyPart.MP_WRIST, PRT_LWRIST},
        {EsmBodyPart.MP_FOREARM, PRT_RFOREARM}, {EsmBodyPart.MP_FOREARM, PRT_LFOREARM},
        {EsmBodyPart.MP_UPPERARM, PRT_RUPPERARM}, {EsmBodyPart.MP_UPPERARM, PRT_LUPPERARM},
        {EsmBodyPart.MP_FOOT, PRT_RFOOT}, {EsmBodyPart.MP_FOOT, PRT_LFOOT},
        {EsmBodyPart.MP_ANKLE, PRT_RANKLE}, {EsmBodyPart.MP_ANKLE, PRT_LANKLE},
        {EsmBodyPart.MP_KNEE, PRT_RKNEE}, {EsmBodyPart.MP_KNEE, PRT_LKNEE},
        {EsmBodyPart.MP_UPPERLEG, PRT_RLEG}, {EsmBodyPart.MP_UPPERLEG, PRT_LLEG},
        {EsmBodyPart.MP_TAIL, PRT_TAIL}
    };

    private static final String XBASE = "meshes/xbase_anim.nif";
    // OpenMW files/settings-default.cfg:1093,1123 @ f4bec41: the
    // first-person base animation skeleton and its kf.
    private static final String XBASE_1ST = "meshes/xbase_anim.1st.nif";

    /**
     * First-person skeleton path by race/sex, mirroring
     * {@code getActorSkeleton} (actorutil.cpp:8-32 @ f4bec41) with
     * the settings-default.cfg literals (:1093 male, :1099 beast,
     * :1108 female). The werewolf race takes {@code wolf/skin.1st.nif}
     * (:1114) first, ahead of beast and sex (actorutil.cpp:23-24
     * @ f4bec41), keyed off the record race via
     * {@link PlayerBodyRules#isWerewolfNpc}.
     */
    public static String firstPersonSkeletonPath(EsmNpc npc, EsmFile.LoadedCell cell) {
        if (npc != null && PlayerBodyRules.isWerewolfNpc(npc.race)) {
            return "meshes/wolf/skin.1st.nif";
        }
        EsmRace race = npc == null || cell == null || npc.race == null ? null
            : cell.races.get(npc.race.toLowerCase(Locale.ROOT));
        if (race != null && race.beast()) {
            return "meshes/base_animkna.1st.nif";
        }
        if (npc != null && npc.female()) {
            return "meshes/base_anim_female.1st.nif";
        }
        return XBASE_1ST;
    }

    /**
     * Weapon attach bone by weapon type (weapontype.cpp @ f4bec41):
     * bows (type 9) hang on {@code Weapon Bone Left} (:262); melee,
     * crossbow, and thrown use {@code Weapon Bone}.
     */
    public static String weaponAttachBone(int weaponType) {
        return weaponType == 9 ? "Weapon Bone Left" : "Weapon Bone";
    }

    /** Arm parts that keep a third-person fallback in first person. */
    static boolean isArmPart(int prt) {
        return prt == PRT_RHAND || prt == PRT_LHAND || prt == PRT_RWRIST
            || prt == PRT_LWRIST || prt == PRT_RFOREARM || prt == PRT_LFOREARM
            || prt == PRT_RUPPERARM || prt == PRT_LUPPERARM;
    }

    /**
     * First-person worn candidate for a bodypart id: the
     * {@code ".1st"} variant when it exists (npcanimation.cpp:872,
     * :878, :894 @ f4bec41 — dot included), else the plain id for
     * arm parts only, else null (part dropped in FP).
     */
    static String firstPersonWornCandidate(String wornId, int prt,
                                           Map<String, EsmBodyPart> bodies) {
        if (wornId == null || wornId.isEmpty()) {
            return null;
        }
        String key = wornId.toLowerCase(Locale.ROOT);
        if (bodies != null && bodies.containsKey(key + ".1st")) {
            return key + ".1st";
        }
        return isArmPart(prt) ? key : null;
    }
    /** Walk TES units/s when the .kf has no Bip01 travel. */
    private static final float WALK_CLIP_FALLBACK = 154.064f;
    private static final float WALK_ANIM_MAX = 10f;
    private static final float WANDER_ARRIVE = 8f;
    /** Another actor this close already owns the dest. */
    private static final float WANDER_OCCUPY = 96f;
    private static final float ANIM_BLEND = 0.2f;
    static final float TURN_EPS = (float) Math.toRadians(0.5f);
    /** Melee combat turn tolerance (aicombat.cpp:491 @ f4bec41): 3 degrees, against 0.5 ranged. */
    static final float TURN_EPS_MELEE = (float) Math.toRadians(3f);
    /** GMST fFleeDistance (vanilla 3000, aicombat.cpp:450-463 @ f4bec41). */
    private static final float FLEE_DISTANCE = 3000f;
    /** Walk only when facing dest; 90° plus a slow turn circles forever. */
    private static final float WALK_ALIGN = (float) Math.toRadians(15f);
    /** Chance a pathgrid dest is anywhere on the connected graph, not nearby. */
    private static final float GRID_FAR = 0.28f;
    private static final float STICK_LIFT = 64f;
    /** Vanilla GMST fIdleChanceMultiplier. A roll above this keeps the plain idle. */
    /** How far R sends an escort, in the direction you are looking. */
    private static final float ESCORT_LEAD = 2048f;
    /** Creatures turn hostile inside this horizontal range and give up past the leash. */
    // Creature aggro range retired with the engageCombat rewrite (updateHostility).
    private static final float LEASH_RANGE = 4096f;
    private static final float IDLE_CHANCE_MULT = 0.75f;
    private static final String[] IDLE_GROUPS = {
        "idle2", "idle3", "idle4", "idle5", "idle6", "idle7", "idle8", "idle9"
    };

    private final Path testdata;
    private final List<MeshGpu> ownedGpus = new ArrayList<>();
    private final Map<String, PartNif> parts = new HashMap<>();
    private final Map<String, KfFile> kfs = new HashMap<>();
    private final List<NpcActor> actors = new ArrayList<>();

    /**
     * Live {@code Game/actors processing range} feed
     * (game.hpp:30-31 @ f4bec41), read per gate evaluation like
     * upstream {@code Settings::game().mActorsProcessingRange}
     * (actors.cpp:628, 2278 @ f4bec41). Default and null-setter read
     * the 7168 settings default; a null-returning supplier does too
     * (DetectionRules.processingRangeFromSetting clamps either way).
     */
    private Supplier<Float> processingRangeSupplier =
        () -> io.github.jvmmw.actor.DetectionRules.PROCESSING_RANGE;

    public void setProcessingRangeSupplier(Supplier<Float> supplier) {
        processingRangeSupplier = supplier == null
            ? () -> io.github.jvmmw.actor.DetectionRules.PROCESSING_RANGE
            : supplier;
    }

    private float processingRange() {
        return io.github.jvmmw.actor.DetectionRules.processingRangeFromSetting(
            processingRangeSupplier.get());
    }

    /**
     * Kill-time clock for {@code CreatureStats.mTimeOfDeath} stamps
     * ({@code creaturestats.cpp:179-184} @ f4bec41): the app supplies
     * the current {@code (hour, day)} as {@code calendar.getGameHour()}
     * / {@code calendar.getDaysPassed()}. Null supplier (the default)
     * stamps nothing, so deaths stay unstamped and the actor respawn
     * pass never fires for them -- fail-open, byte-identical to no
     * pass. A stamp with a non-finite hour or one outside
     * {@code [0, 24)} (the {@code TimeStamp} invariant) is dropped.
     */
    private Supplier<io.github.jvmmw.save.CellRespawnState.Stamp> deathStampSupplier;

    /** Wire the kill-time clock; null clears it (deaths go unstamped). */
    public void setDeathStampSupplier(
            Supplier<io.github.jvmmw.save.CellRespawnState.Stamp> supplier) {
        deathStampSupplier = supplier;
    }

    /** Stamp one fresh death from the wired clock; no clock or a bad hour leaves no stamp. */
    private void stampTimeOfDeath(NpcActor actor) {
        if (deathStampSupplier == null) {
            return;
        }
        io.github.jvmmw.save.CellRespawnState.Stamp stamp = deathStampSupplier.get();
        if (stamp == null || !Float.isFinite(stamp.hour())
                || stamp.hour() < 0.0f || stamp.hour() >= 24.0f) {
            return;
        }
        actor.timeOfDeath = stamp;
    }

    /** Kill-time death stamp of the live actor for {@code ref}, or null when unstamped/dead-never. */
    public io.github.jvmmw.save.CellRespawnState.Stamp timeOfDeathOf(io.github.jvmmw.esm.CellRef ref) {
        NpcActor actor = actorForRef(ref);
        return actor == null ? null : actor.timeOfDeath;
    }

    /** Lua event listeners (luamanagerimp.cpp actorDied/onHit @ f4bec41). */
    public interface DeathListener { void onActorDied(CellRef ref); }
    public interface HitListener { void onActorHit(CellRef target, CellRef attacker); }
    private DeathListener deathListener;
    private HitListener hitListener;
    public void setDeathListener(DeathListener listener) { this.deathListener = listener; }
    public void setHitListener(HitListener listener) { this.hitListener = listener; }

    /** Player disease contraction notice (disease.hpp:68-84 @ f4bec41). */
    public interface DiseaseListener { void onPlayerContracted(EsmSpell spell); }
    private DiseaseListener diseaseListener;
    public void setDiseaseListener(DiseaseListener listener) { this.diseaseListener = listener; }

    /**
     * Proximity "hello" voice dispatch (actors.cpp:545 @ f4bec41:
     * DialogueManager->say(actor, "hello")): the app-side seam plays
     * the line and returns the say() result, false when no line
     * played. Null listener reads false, so an unwired builder
     * advances the greeting state to Done without firing again.
     */
    public interface GreetingListener { boolean onProximityGreeting(CellRef ref, String npcId); }
    private GreetingListener greetingListener;
    public void setGreetingListener(GreetingListener listener) { this.greetingListener = listener; }

    /** Shared hello poll clock (actors.cpp:240,1505-1506,1655 @ f4bec41). */
    private float helloPollTimer;
    /** Player dead, handed in per frame (actors.cpp:536 @ f4bec41 gate). */
    private boolean playerDeadGreeting;

    /** Live actor list for the debug path publisher (actorspaths.cpp @ f4bec41). */
    public List<NpcActor> actors() {
        return actors;
    }

    // Lua service accessors (openmw.nearby/world/magic/animation): plain data
    // so callers outside this package never touch the package-private actor type.
    /** Placement refs of all live actors, in spawn order. */
    public List<CellRef> actorCellRefs() {
        List<CellRef> out = new ArrayList<>();
        for (NpcActor actor : actors) {
            if (actor.cellRef != null) {
                out.add(actor.cellRef);
            }
        }
        return out;
    }

    private NpcActor actorForRef(CellRef ref) {
        if (ref == null) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (actor.cellRef == ref) {
                return actor;
            }
        }
        return null;
    }

    /** Spell ids the live actor for {@code ref} knows (record spells until learnt); empty when none. */
    public List<String> actorSpellIds(CellRef ref) {
        NpcActor actor = actorForRef(ref);
        if (actor == null) {
            return List.of();
        }
        if (actor.creature && actor.creaRecord != null) {
            return new ArrayList<>(actor.creaRecord.spells);
        }
        return actor.spells != null ? actor.spells.getSpells() : List.of();
    }

    /** Live TES position of the actor for {@code ref}, or null when no live actor. */
    public float[] actorPositionTes(CellRef ref) {
        NpcActor actor = actorForRef(ref);
        return actor == null ? null : new float[] {actor.tesPos[0], actor.tesPos[1], actor.tesPos[2]};
    }

    /** Placement ref of live actor {@code index} in spawn order, or null out of range. */
    public CellRef actorRefAt(int index) {
        return index < 0 || index >= actors.size() ? null : actors.get(index).cellRef;
    }

    /** True when a live actor exists for {@code ref} and is not dead. */
    public boolean actorAlive(CellRef ref) {
        NpcActor actor = actorForRef(ref);
        return actor != null && actor.vitals != null && actor.vitals.health > 0;
    }

    /** True when the actor's kf carries this animation group (Lua hasAnimation). */
    public boolean actorHasAnimationGroup(CellRef ref, String group) {
        NpcActor actor = actorForRef(ref);
        return actor != null && actor.kf != null && actor.kf.hasGroup(group);
    }

    /** Current animation group of the live actor for {@code ref}, or null. */
    public String actorCurrentGroup(CellRef ref) {
        NpcActor actor = actorForRef(ref);
        return actor != null && actor.idle != null ? actor.idle.group : null;
    }

    /** Live spell store of the actor for {@code ref}, or null (Lua magic seam). */
    public io.github.jvmmw.actor.Spells actorSpells(CellRef ref) {
        NpcActor actor = actorForRef(ref);
        return actor != null ? actor.spells : null;
    }

    /** Current time inside {@code group} for the actor, or -1 when not playing it. */
    public float actorAnimTime(CellRef ref, String group) {
        NpcActor actor = actorForRef(ref);
        if (actor == null || actor.idle == null || group == null
                || !group.equalsIgnoreCase(actor.idle.group)) {
            return -1f;
        }
        return actor.idle.time;
    }

    /** Time of a text key (exact text, case-insensitive) in the actor's kf, or -1. */
    public float actorTextKeyTime(CellRef ref, String key) {
        NpcActor actor = actorForRef(ref);
        if (actor == null || actor.kf == null || key == null) {
            return -1f;
        }
        for (KfFile.TextKey textKey : actor.kf.textKeys) {
            if (key.equalsIgnoreCase(textKey.text)) {
                return textKey.time;
            }
        }
        return -1f;
    }

    /** Move the live actor for {@code ref} to a TES position (Lua teleport). */
    public boolean teleportActorTo(CellRef ref, float x, float y, float z) {
        NpcActor actor = actorForRef(ref);
        if (actor == null) {
            return false;
        }
        actor.tesPos[0] = x;
        actor.tesPos[1] = y;
        actor.tesPos[2] = z;
        if (ref != null) {
            ref.pos[0] = x;
            ref.pos[1] = y;
            ref.pos[2] = z;
        }
        return true;
    }
    private final Ray pickRay = new Ray();
    private final BoundingBox pickBox = new BoundingBox();
    private final Vector3 pickHit = new Vector3();
    private final Vector3 pickCenter = new Vector3();
    private final Vector3 pickClosest = new Vector3();
    private final Vector3 aimPoint = new Vector3();
    private final Map<Long, PathgridGraph> graphs = new HashMap<>();
    private final Random wanderRng = new Random();
    private final Random combatRng = new Random();
    /** Player snapshot handed in each frame before {@link #update}; null until the first hand-in. */
    /** Player body for third-person view. Built per cell, driven by the app, never in the actor list. */
    private NpcActor playerAvatar;
    /** Template starting clothes by item id, kept when the player re-dresses. */
    private List<String> avatarSeedIds;
    /**
     * Merged-content generation the built player avatar (and its seed
     * list) were dressed under; stamped from {@code ProbeContent} at
     * build time, the same bind {@code buildAvatar}'s cell came from.
     * The path-keyed {@code parts}/{@code kfs} caches need no stamp:
     * they wrap {@code GpuCache} templates keyed by VFS path, and the
     * VFS does not follow the content load order. Null (headless, or
     * never built) reads fail-open as current.
     */
    private volatile EsmFile avatarContentStamp;

    /** Stamp the player avatar against this merged content; null clears. */
    public void bindContent(EsmFile content) {
        avatarContentStamp = content;
    }

    /** The stamped merged content for the built avatar, or null. */
    public EsmFile avatarContentStamp() {
        return avatarContentStamp;
    }

    /**
     * True only when stamped to a different non-null generation than
     * {@code current}; either side null reads as current (fail-open).
     */
    public boolean playerAvatarStaleFor(EsmFile current) {
        return avatarContentStamp != null && current != null && avatarContentStamp != current;
    }

    /**
     * Drop the built player avatar and its seed list when the stamp
     * predates {@code current}, and restamp. The next build/re-dress
     * re-reads race/head/hair and BODP selections from a cell of the
     * new merge. Returns true when the generation had moved (whether
     * or not a body was built). Call at the content-swap point only,
     * never mid-draw: disposal frees the body's skinned meshes.
     */
    public boolean invalidatePlayerAvatarFor(EsmFile current) {
        if (!playerAvatarStaleFor(current)) {
            return false;
        }
        disposePlayerAvatar();
        avatarSeedIds = null;
        avatarContentStamp = current;
        return true;
    }



    private CombatRules.Fighter playerFighter;
    private float playerFwdX;
    private float playerFwdY;
    /** Actor strike results waiting for the app to drain after the cell update. */
    private float pendingPlayerDamage;
    /** Per-strike (damage, fatigueDrained) awaiting app-side knockdown rolls. */
    private final java.util.List<float[]> pendingPlayerKnockdownStrikes = new java.util.ArrayList<>();
    private float pendingPlayerMagicka;
    private float pendingBlockFatigue;
    /** Player blocks since the last drain, for Block skill progress. */
    private int pendingBlockHits;
    /** Player hits that reached worn armor since the last drain, for armor skill progress. */
    private int pendingArmorHits;
    /** Last player-arrow impact waiting for the app log and enemy bar drain. */
    private boolean hasPendingShot;
    private SceneNode pendingShotTarget;
    private float pendingShotDamage;
    private boolean pendingShotHit;
    /** NPC shots fired inside combatStep, spawned by the cell builder after the update. */
    static final int PENDING_SHOTS = 16;
    int pendingShotCount;
    /** Scratch out vector for CombatRules.aimDirToMovingTarget (single threaded update). */
    final float[] aimOut = new float[3];
    /** Scratch GL combat-target chest for aim calls. */
    final float[] aimGlScratch = new float[3];
    final float[] pendingShotPos = new float[PENDING_SHOTS * 3];
    final float[] pendingShotVel = new float[PENDING_SHOTS * 3];
    final double[] pendingShotRaw = new double[PENDING_SHOTS];
    final int[] pendingShotSkill = new int[PENDING_SHOTS];
    final int[] pendingShotAgility = new int[PENDING_SHOTS];
    final int[] pendingShotLuck = new int[PENDING_SHOTS];
    final int[] pendingShotStrength = new int[PENDING_SHOTS];
    final float[] pendingShotFatigueTerm = new float[PENDING_SHOTS];
    final float[] pendingShotWeaponWeight = new float[PENDING_SHOTS];
    final float[] pendingShotDraw = new float[PENDING_SHOTS];
    final float[] pendingShotFortifyAttack = new float[PENDING_SHOTS];
    final float[] pendingShotBlind = new float[PENDING_SHOTS];
    final SceneNode[] pendingShotShooter = new SceneNode[PENDING_SHOTS];
    final EsmObject[] pendingShotAmmo = new EsmObject[PENDING_SHOTS];
    final EsmObject[] pendingShotWeapon = new EsmObject[PENDING_SHOTS];
    /** Bolt payloads queued beside the arrow fields; a null spell marks an arrow. */
    final EsmSpell[] pendingShotSpell = new EsmSpell[PENDING_SHOTS];
    final EsmMagicEffect[][] pendingShotMgefs = new EsmMagicEffect[PENDING_SHOTS][];
    final float[] pendingShotCasterWillpower = new float[PENDING_SHOTS];
    final float[] pendingShotCasterLuck = new float[PENDING_SHOTS];
    final float[] pendingShotCasterFatigue = new float[PENDING_SHOTS];
    final float[] pendingShotCasterUncapped = new float[PENDING_SHOTS];
    /** Seconds between NPC cast attempts. */
    static final float CAST_COOLDOWN_SECONDS = 2.0f;
    /** Cast and touch glow flashes waiting for the cell builder to spawn them into the pool. */
    static final int PENDING_FLASHES = 16;
    int pendingFlashCount;
    final float[] pendingFlashPos = new float[PENDING_FLASHES * 3];
    final int[] pendingFlashKind = new int[PENDING_FLASHES];
    /** Spell-hit bursts owner wired by the cell builder (batch-next28); null until then. */
    private ParticleBursts particleBursts;

    public void setParticleBursts(ParticleBursts bursts) {
        particleBursts = bursts;
    }
    /** Last landed player bolt waiting for the app enemy-bar drain. */
    private boolean hasPendingSpell;
    private SceneNode pendingSpellTarget;
    /** The player's live effect instances. Ticked by the app through {@link #tickPlayerEffects}. */
    private final List<EffectInstance> playerEffects = new ArrayList<>();
    /** Last player pools seen by a tick, so a wholesale clear can reverse pool writes. */
    private ActorStats playerEffectStats;
    /** Player Willpower handed in per frame beside the fighter snapshot, for target rolls. */
    private float playerWillpower = 40f;
    /** Player capsule half extents (BulletWorld RADIUS and HEIGHT) for hit contact. */
    private final float playerHalfY = 30f;
    private final float playerHalfZ = 64f;
    /** Minus sine of pitch for the player, handed in per frame (getHitContact vertical checks). */
    private float playerVerticalAngle;
    /** Player swim, flight, or levitation for the Z-axis exemption, handed in per frame. */
    private boolean playerCanMoveByZ;
    /** Player swimming (OpenMW isSwimming point), handed in per frame for AI ratings. */
    private boolean playerSwimming;
    /** Player werewolf form and the sWerewolfClawMult global, handed in per frame. */
    private boolean playerWerewolf;
    private float playerClawMult = 1f;
    /** Player pooled item instances (condition and charge), owned by the app. */
    private java.util.Map<String, ItemInstance> playerItems = new java.util.HashMap<>();
    /** Player worn slot to record id map, owned by the app; worn-slot breaks write through. */
    private java.util.Map<Integer, String> playerWornSlots = new java.util.HashMap<>();
    /** Player per-unit store state (Phase 3 cut-over); shares the app's live refs. */
    private io.github.jvmmw.esm.ContainerStore playerStore;
    private java.util.Map<Integer, io.github.jvmmw.esm.ItemUnit> playerWornUnits = new java.util.HashMap<>();
    /** Set when a worn-slot break changed the app's worn map; the app rebuilds the avatar. */
    private boolean playerWornChanged;
    /** Sneak training timers (actors.cpp:1942-1994 @ f4bec41). */
    private float sneakTimer;
    private float sneakSkillTimer;
    private int pendingSneakAvoidNotice;
    private int pendingEnchantStrikes;
    /** Player modified skills and attributes for enemy AI ratings, handed in per frame. */
    private int[] playerSkills;
    private int[] playerAttributes;
    private float playerEncumbrance;
    private float playerCapacity;
    private float playerMagickaCurrent;
    private int playerDrawState;
    private boolean playerHasArmor;
    private boolean playerHasWeapon;
    /** Randomized hit point on the last melee target (TES coords), for hit effects. */
    public final Vector3 lastMeleeHitPos = new Vector3();
    /** Cell of the latest update; caster picks and enchant lookups read its spell tables. */
    private EsmFile.LoadedCell currentCell;
    /** Latest accumulated game hours from update, for power cooldowns. */
    private float hoursPassedNow;
    /** Reused delivery scratch: filtered lines and their magnitude and resist rolls. */
    private final List<EsmEffect> lineScratch = new ArrayList<>();
    private int[] magnitudeRollScratch = new int[8];
    private float[] resistRollScratch = new float[8];
    /** Reused NPC school-skill scratch, filled per cast pick so no array is made per frame. */
    private final int[] schoolScratch = new int[6];
    private final float[] hourUnused = new float[1];
    private final float[] followerPos = new float[3];
    private float playerX;
    private float playerY;
    private float playerZ;
    private boolean playerKnown;
    private String navWorld = "";
    private final Matrix4 id = new Matrix4();
    private final Vector3 tmp = new Vector3();
    private final Vector3 tmpS = new Vector3();
    private final Vector3 tmpFrom = new Vector3();
    private final Quaternion tmpQ = new Quaternion();
    private final Quaternion tmpQ2 = new Quaternion();
    private final Quaternion tmpQ3 = new Quaternion();
    private final Quaternion tmpQz = new Quaternion();
    private final Quaternion tmpFromQ = new Quaternion();
    private final List<float[]> farPool = new ArrayList<>();
    private final List<float[]> nearPool = new ArrayList<>();
    /** New pathgrid or carpet queries left this frame. Stepping a path does not use one. */
    private int navBudget;
    private int frameIndex;

    public NpcMannequin(Path testdata) {
        this.testdata = testdata;
    }

    public void setNavWorld(String world) {
        navWorld = world == null ? "" : world;
    }

    public void dispose() {
        for (MeshGpu gpu : ownedGpus) {
            gpu.dispose();
        }
        ownedGpus.clear();
        parts.clear();
        kfs.clear();
        actors.clear();
        graphs.clear();
    }

    /**
     * Live-toggle take (worldimp.cpp:758-785 @ f4bec41, Scene::removeObjectFromScene
     * mechanics cleanup): identity scan for the actor placed from {@code ref},
     * iterator-remove, skipping {@code exclude} (the player avatar). Null on
     * miss. Pure over the given list so tests pin it headless.
     */
    /**
     * Batch-next21 slice 1 (A4): corpse loot holder for a scripted
     * {@code Activate} on a corpse ref (interpretercontext.cpp:440-453
     * @ f4bec41 re-enters the standard loot action). Identity scan
     * for the dead actor placed from {@code ref}, lazy corpse build
     * like {@link #nearestCorpse}. Null on miss.
     */
    ContainerOpen.Placed corpseForRef(CellRef ref, EsmFile.LoadedCell cell) {
        if (ref == null) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (actor.dead && actor.cellRef == ref) {
                if (actor.corpse == null) {
                    actor.corpse = buildCorpse(actor, cell);
                }
                return actor.corpse;
            }
        }
        return null;
    }

    static NpcActor takeActorByRef(List<NpcActor> actors, CellRef ref, NpcActor exclude) {
        if (actors == null || ref == null) {
            return null;
        }
        Iterator<NpcActor> it = actors.iterator();
        while (it.hasNext()) {
            NpcActor actor = it.next();
            if (actor != exclude && actor.cellRef == ref) {
                it.remove();
                return actor;
            }
        }
        return null;
    }

    /** Remove the live actor for {@code ref} (player avatar excluded) and hide it. */
    NpcActor removeActorByRef(CellRef ref) {
        NpcActor removed = takeActorByRef(actors, ref, playerAvatar);
        if (removed != null && removed.placed != null) {
            removed.placed.visible = false;
        }
        return removed;
    }

    /** Re-add a previously removed actor (worldimp.cpp:718-738 @ f4bec41). */
    void restoreActor(NpcActor actor) {
        if (actor == null || actor == playerAvatar) {
            return;
        }
        for (NpcActor live : actors) {
            if (live == actor) {
                return;
            }
        }
        actors.add(actor);
        if (actor.placed != null) {
            actor.placed.visible = true;
        }
    }

    /** Move actors standing in kept tiles (and their owned GPU meshes) from the old builder. */
    void takeActorsFrom(NpcMannequin live, Set<Long> keptTileKeys) {
        if (live == null || live == this || keptTileKeys == null || keptTileKeys.isEmpty()) {
            return;
        }
        Set<MeshGpu> keptGpus = Collections.newSetFromMap(new IdentityHashMap<>());
        Iterator<NpcActor> it = live.actors.iterator();
        while (it.hasNext()) {
            NpcActor actor = it.next();
            if (actor.placed != null && keptTileKeys.contains(actor.placed.tileKey())) {
                actors.add(actor);
                it.remove();
                // Ownership follows the WHOLE placed subtree, not just skins:
                // rigid meshes (netch jelly/bell) live outside actor.skins, and
                // leaving them in the old list let the old builder dispose
                // buffers the new scene still draws (stretch/explosion).
                collectSubtreeMeshes(actor.placed, keptGpus);
            }
        }
        Iterator<MeshGpu> git = live.ownedGpus.iterator();
        while (git.hasNext()) {
            MeshGpu gpu = git.next();
            if (keptGpus.contains(gpu)) {
                ownedGpus.add(gpu);
                git.remove();
            }
        }
    }

    /** Every mesh under {@code root} (inclusive), for ownership transfer. */
    static void collectSubtreeMeshes(SceneNode root, java.util.Set<MeshGpu> out) {
        if (root == null) {
            return;
        }
        java.util.ArrayDeque<SceneNode> stack = new java.util.ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            SceneNode node = stack.pop();
            for (MeshInstance mi : node.meshes) {
                if (mi.mesh != null) {
                    out.add(mi.mesh);
                }
            }
            for (SceneNode child : node.children) {
                stack.push(child);
            }
        }
    }

    /**
     * OpenMW Actors::getEnemiesNearby(player) (actors.cpp:2273-2295
     * @ f4bec41): any living actor within the processing range that
     * is in combat with the player, or aggressive toward the player
     * without being a follower. Pure-water creatures never count.
     * Range is the live Game/actors processing range setting
     * (actors.cpp:2278 @ f4bec41; game.hpp:30-31, default 7168).
     */
    public boolean enemiesNearby() {
        final float range = processingRange();
        for (NpcActor actor : actors) {
            if (actor.dead || actor.vitals.dead()) {
                continue;
            }
            if (actor.creature && actor.creaRecord != null && actor.creaRecord.pureWater()) {
                continue;
            }
            float dx = actor.tesPos[0] - playerX;
            float dy = actor.tesPos[1] - playerY;
            float dz = actor.tesPos[2] - playerZ;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > range) {
                continue;
            }
            if (actor.hostile) {
                return true;
            }
            if (!isPlayerFollower(actor) && actorIsAggressive(actor, dist)) {
                return true;
            }
        }
        return false;
    }

    /**
     * OpenMW Actors::rest for every loaded actor (cellstore.cpp:99-106,
     * actors.cpp:843-911, 1876-1892 @ f4bec41): vitals restore only;
     * effect ageing rides {@link #tickActorEffects} on the instant
     * paths. Normalized encumbrance reads 0 (actors carry no tracked
     * inventory weight here yet).
     */
    public void restLoadedActors(float hours, boolean sleep, float fRestMagicMult,
                                 float fFatigueReturnBase, float fFatigueReturnMult, float fEndFatigueMult,
                                 double timeScale) {
        if (hours <= 0f) {
            return;
        }
        for (NpcActor actor : actors) {
            if (actor.dead || actor.vitals.dead()) {
                continue;
            }
            float endurance = actor.stats.modifiedAttribute(5);
            float intelligence = actor.stats.modifiedAttribute(1);
            float stuntedMag = effectAggregate(actor.effects, MagicRules.EFFECT_STUNTED_MAGICKA);
            double magickaHours = io.github.jvmmw.actor.StuntedMagickaDuration.magickaRestoreHoursBulk(
                    stuntedMag,
                    io.github.jvmmw.actor.StuntedMagickaDuration.stuntedDuration(actor.effects),
                    timeScale, hours);
            io.github.jvmmw.actor.RestRules.restoreBulk(actor.vitals, endurance, intelligence,
                    fRestMagicMult, 0f, fFatigueReturnBase, fFatigueReturnMult, fEndFatigueMult,
                    sleep, hours, magickaHours);
        }
    }

    /**
     * Bulk effect ageing for the instant rest paths (travel, training,
     * jail), mirroring Actors::rest's adjustMagicEffects call
     * (actors.cpp:1876-1919 @ f4bec41). Dead actors still age out
     * upstream only via their own corpse handling; skip them here.
     */
    public void tickActorEffects(float seconds) {
        if (seconds <= 0f) {
            return;
        }
        for (NpcActor actor : actors) {
            if (actor.dead) {
                continue;
            }
            EffectInstances.tick(actor.effects, actor.vitals, actor.stats, seconds,
                    DebugVars.combat, combatRng, spellTypeOf, sunDamageScale());
            if (actor.stats != null) {
                actor.stats.tickKnockdown(seconds);
            }
        }
    }

    /** TEMP chase diagnostic for the F3 dump: every hostile actor's sight and walk state. */
    public String hostileSummary() {
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (NpcActor actor : actors) {
            if (!actor.hostile || actor.dead || actor.vitals.dead() || shown >= 6) {
                continue;
            }
            shown++;
            float dx = playerX - actor.tesPos[0];
            float dy = playerY - actor.tesPos[1];
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float chestZ = actor.tesPos[2] + 64f * actor.sz;
            boolean blocked = BulletWorld.blockedSegment(actor.tesPos[0], chestZ, -actor.tesPos[1],
                playerX, playerZ + 64f, -playerY);
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(actor.placed.name)
                .append(":b").append(blocked ? 1 : 0)
                .append("w").append(actor.walking ? 1 : 0)
                .append("d").append((int) dist)
                .append("wp").append(actor.waypoints.size())
                .append("a").append(actor.ammoLeft)
                .append(":").append(actor.idle != null && actor.idle.group != null ? actor.idle.group : "-");
        }
        return out.length() == 0 ? "-" : out.toString();
    }

    /** TEMP diagnostic: true when this placed root belongs to a registered actor. */
    public boolean hasPlaced(SceneNode placed) {
        for (NpcActor actor : actors) {
            if (actor.placed == placed) {
                return true;
            }
        }
        return false;
    }

    /** TEMP vanishing-skin diagnostic: every actor nearest-first, for the F3 file dump. */
    public String allActorsSummary() {
        List<NpcActor> sorted = new ArrayList<>(actors);
        sorted.sort((a, b) -> {
            float ax = playerX - a.tesPos[0];
            float ay = playerY - a.tesPos[1];
            float bx = playerX - b.tesPos[0];
            float by = playerY - b.tesPos[1];
            return Float.compare(ax * ax + ay * ay, bx * bx + by * by);
        });
        StringBuilder out = new StringBuilder();
        List<MeshInstance> tree = new ArrayList<>();
        int idx = 0;
        for (NpcActor actor : sorted) {
            float dx = playerX - actor.tesPos[0];
            float dy = playerY - actor.tesPos[1];
            int stale = 0;
            for (MeshInstance skin : actor.skins) {
                if (MeshGpu.drawClock - skin.mesh.drawStamp > 3) {
                    stale++;
                }
            }
            tree.clear();
            collectSkins(actor.placed, tree);
            String clip = actor.idle != null && actor.idle.group != null ? actor.idle.group : "-";
            out.append(idx++).append(' ').append(actor.placed.name)
                .append(" d=").append((int) Math.sqrt(dx * dx + dy * dy))
                .append(" stale=").append(stale).append('/').append(actor.skins.size())
                .append(" tree=").append(tree.size())
                .append(" view=").append(actor.wasInView ? 1 : 0)
                .append(" dead=").append(actor.dead ? 1 : 0)
                .append(" clip=").append(clip)
                .append(" sp=").append(actor.specialIdle ? 1 : 0)
                .append(" wk=").append(actor.playingWalk ? 1 : 0)
                .append(" kf=").append(actor.kf != null ? actor.kf.filename : "-")
                .append('\n');
        }
        return out.toString();
    }

    /** TEMP wall hunt: nearest actors with TES offset and depth below the floor under them. */
    public String nearActorsSummary() {
        List<NpcActor> sorted = new ArrayList<>(actors);
        sorted.sort((a, b) -> {
            float ax = a.tesPos[0] - playerX;
            float ay = a.tesPos[1] - playerY;
            float bx = b.tesPos[0] - playerX;
            float by = b.tesPos[1] - playerY;
            return Float.compare(ax * ax + ay * ay, bx * bx + by * by);
        });
        StringBuilder out = new StringBuilder();
        int shown = Math.min(sorted.size(), 6);
        for (int i = 0; i < shown; i++) {
            NpcActor actor = sorted.get(i);
            float dx = actor.tesPos[0] - playerX;
            float dy = actor.tesPos[1] - playerY;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float floor = BulletWorld.floorY(actor.tesPos[0], actor.tesPos[2] + 512f, -actor.tesPos[1]);
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(actor.placed.name)
                .append(" d").append((int) dist)
                .append(" r(").append((int) dx).append(',').append((int) dy).append(')');
            if (Float.isNaN(floor)) {
                out.append(" sunk?");
            } else {
                out.append(" sunk").append((int) (actor.tesPos[2] - floor));
            }
            out.append(" wk").append(actor.walking ? 1 : 0)
                .append(" dead").append(actor.dead ? 1 : 0);
        }
        return out.length() == 0 ? "-" : out.toString();
    }

    /** Keep overlapping wanderers on their last TES pose when the 5×5 rebuilds. */
    void copyWanderFrom(NpcMannequin live, EsmFile.LoadedCell cell) {
        if (live == null || live == this) {
            return;
        }
        Map<String, NpcActor> byKey = new HashMap<>();
        for (NpcActor actor : actors) {
            if (!actor.refKey.isEmpty()) {
                byKey.put(actor.refKey, actor);
            }
        }
        for (NpcActor src : live.actors) {
            if (src.refKey.isEmpty()) {
                continue;
            }
            NpcActor dst = byKey.get(src.refKey);
            if (dst == null) {
                continue;
            }
            dst.tesPos[0] = src.tesPos[0];
            dst.tesPos[1] = src.tesPos[1];
            dst.tesPos[2] = src.tesPos[2];
            dst.yaw = src.yaw;
            dst.destX = src.destX;
            dst.destY = src.destY;
            dst.destRange = src.destRange;
            dst.onGrid = src.onGrid;
            dst.walking = src.walking;
            dst.travelWalk = src.travelWalk;
            dst.travelSettled = src.travelSettled;
            dst.followHeld = src.followHeld;
            dst.followAimX = src.followAimX;
            dst.followAimY = src.followAimY;
            dst.escortTight = src.escortTight;
            dst.escortHeld = src.escortHeld;
            dst.idleLeft = src.idleLeft;
            dst.waypoints.clear();
            dst.waypoints.addAll(src.waypoints);
            dst.packages.clear();
            for (AiPackage pack : src.packages) {
                dst.packages.add(pack.copy());
            }
            dst.wanderDistance = src.wanderDistance;
            dst.water = src.water;
            dst.hoursLeft = src.hoursLeft;
            dst.seenSpent = src.seenSpent;
            dst.spentReady = src.spentReady;
            dst.badIdles = src.badIdles;
            dst.idleChosen = src.idleChosen;
            dst.dead = src.dead;
            dst.timeOfDeath = src.timeOfDeath;
            dst.hostile = src.hostile;
            dst.murdered = src.murdered;
            dst.attackCooldownLeft = src.attackCooldownLeft;
            dst.ammoLeft = src.ammoLeft;
            dst.store = src.store;
            dst.storeSeeded = src.storeSeeded;
            rebindWornUnits(dst);
            dst.spells = src.spells;
            dst.vitals.health = src.vitals.health;
            dst.vitals.fatigue = src.vitals.fatigue;
            dst.corpse = src.corpse;
            dst.graph = src.graph == PathgridGraph.NONE ? PathgridGraph.NONE : graphFor(cell, dst.tesPos);
            placeActorOnFloor(dst);
            EsmTransforms.setActorLocal(dst.placed.local, dst.tesPos, dst.yaw, dst.sx, dst.sy, dst.sz);
            if (dst.walking) {
                if (playGroup(dst, "walkforward")) {
                    dst.playingWalk = true;
                    dst.noWalk = false;
                }
            }
        }
    }

    public SceneNode build(EsmNpc npc, CellRef ref, EsmFile.LoadedCell cell) throws Exception {
        return build(npc, ref, cell, false, npcVampireHead(npc, cell));
    }

    /**
     * Build with an optional first-person variant: the {@code .1st}
     * skeleton (custom npc.model ignored, npcanimation.cpp:511-516
     * @ f4bec41), no head/hair, first-person skins and worn arm
     * parts, weapon on its attach bone. Falls back to the
     * third-person skeleton when the {@code .1st} mesh is absent.
     */
    private SceneNode build(EsmNpc npc, CellRef ref, EsmFile.LoadedCell cell,
                            boolean firstPerson) throws Exception {
        return build(npc, ref, cell, firstPerson, npcVampireHead(npc, cell));
    }

    private SceneNode build(EsmNpc npc, CellRef ref, EsmFile.LoadedCell cell,
                            boolean firstPerson, boolean vampireHead) throws Exception {
        String defaultSkel = defaultSkeletonPath(npc, cell);
        boolean werewolf = PlayerBodyRules.isWerewolfNpc(npc.race);
        String smodel = defaultSkel;
        boolean custom = false;
        if (firstPerson) {
            String fp = firstPersonSkeletonPath(npc, cell);
            if (TestData.vfsExists(fp)) {
                smodel = fp;
            }
        } else if (!werewolf && !npc.model.isEmpty()) {
            // Werewolf form ignores a custom record model (npcanimation.cpp:511 @ f4bec41).
            String mesh = TexturePaths.normalizeMeshPath(npc.model);
            if (!isDefaultSkeleton(mesh)) {
                smodel = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
                custom = true;
            }
        }
        SceneNode skeleton = cloneTree(skeleton(smodel));
        SceneNode placed = new SceneNode();
        placed.name = npc.id;
        placed.actor = true;
        placed.firstPerson = firstPerson;
        placed.addChild(skeleton);
        skeleton.updateWorld(id);
        Map<String, Matrix4> boneWorld = new HashMap<>();
        Map<String, SceneNode> boneNodes = new HashMap<>();
        collectBones(skeleton, boneWorld, boneNodes);
        // Bind-pose bone worlds, kept for wear-break skin re-attach
        // (refreshActorDressing): the live actor.boneWorld is re-posed
        // every frame and cannot bind a fresh skin.
        Map<String, Matrix4> bindBoneWorld = new HashMap<>();
        for (Map.Entry<String, Matrix4> e : boneWorld.entrySet()) {
            bindBoneWorld.put(e.getKey(), new Matrix4(e.getValue()));
        }
        Map<Integer, List<SceneNode>> slotNodes = new HashMap<>();
        int[] priority = new int[PRT_COUNT];
        ResolvedInventory inv = resolveInventory(npc, cell, combatRng);
        EsmObject[] equipped = autoEquipIds(inv.ids, npc, cell);
        for (int[] slot : SLOT_LIST) {
            EsmObject item = equipped[slot[0]];
            if (item == null) {
                continue;
            }
            int prio = ((slot[1] + 1) << 1) + ("ARMO".equals(item.rec) ? 1 : 0);
            // Dressing nodes this slot attaches, keyed by EquipRules
            // slot: a wear break at zero hides exactly these (see
            // refreshActorDressing), the NPC analogue of the player
            // rebuildPlayerAvatar re-dress.
            Set<SceneNode> beforeSlot = snapshotNodes(placed);
            addPartGroup(npc, cell, item, prio, priority, placed, boneWorld, boneNodes,
                firstPerson);
            int equipSlot = EquipRules.slotFor(item);
            if (equipSlot >= 0) {
                slotNodes.put(equipSlot, newTopNodes(placed, beforeSlot));
            }
            if (slot[0] == SLOT_ROBE) {
                for (int p : ROBE_RESERVE) {
                    if (prio > priority[p]) {
                        priority[p] = prio;
                    }
                }
            } else if (slot[0] == SLOT_SKIRT) {
                if (prio > priority[PRT_GROIN]) {
                    priority[PRT_GROIN] = prio;
                }
                if (prio > priority[PRT_RLEG]) {
                    priority[PRT_RLEG] = prio;
                }
                if (prio > priority[PRT_LLEG]) {
                    priority[PRT_LLEG] = prio;
                }
            }
        }
        String headMesh = firstPerson ? "" : bodyModel(cell, npc.head);
        if (vampireHead && !werewolf && !firstPerson && !headMesh.isEmpty()) {
            // NpcAnimation::rebuild vampire head (npcanimation.cpp:480-488 @ f4bec41);
            // the werewolf form never takes it (:489-491).
            String vampHead = vampireHeadMesh(cell, npc);
            if (!vampHead.isEmpty()) {
                headMesh = vampHead;
            }
        }
        String hairMesh = firstPerson ? "" : bodyModel(cell, npc.hair);
        if (werewolf && !firstPerson) {
            // Werewolf head/hair by bodypart id (npcanimation.cpp:468-469 @ f4bec41);
            // absent parts keep the record head/hair (fail-open, as the vampire swap).
            String wolfHead = werewolfHeadMesh(cell);
            if (!wolfHead.isEmpty()) {
                headMesh = wolfHead;
            }
            String wolfHair = werewolfHairMesh(cell);
            if (!wolfHair.isEmpty()) {
                hairMesh = wolfHair;
            }
        }
        if (priority[PRT_HEAD] < 1 && !headMesh.isEmpty()) {
            attachPart(PRT_HEAD, headMesh, placed, boneWorld, boneNodes);
            priority[PRT_HEAD] = 1;
        }
        if (priority[PRT_HAIR] < 1 && priority[PRT_HEAD] <= 1 && !hairMesh.isEmpty()) {
            attachPart(PRT_HAIR, hairMesh, placed, boneWorld, boneNodes);
            priority[PRT_HAIR] = 1;
        }
        // Werewolf form takes no racial skins (npcanimation.cpp:1195-1196 @ f4bec41).
        EsmBodyPart[] skins = werewolf ? new EsmBodyPart[PRT_COUNT] : racialSkin(npc, cell, firstPerson);
        Set<Integer> skinShown = new HashSet<>();
        for (int part = PRT_NECK; part < PRT_COUNT; part++) {
            if (priority[part] < 1 && skins[part] != null && !skins[part].model.isEmpty()) {
                attachPart(part, TexturePaths.normalizeMeshPath(skins[part].model), placed, boneWorld, boneNodes);
                skinShown.add(part);
            }
        }
        NpcActor actor = new NpcActor(placed, skeleton, boneNodes);
        actor.armorSlotNodes.putAll(slotNodes);
        actor.bindBoneWorld = bindBoneWorld;

        actor.skinPartsShown.addAll(skinShown);
        actor.vitals = io.github.jvmmw.actor.ActorVitals.fromNpc(npc);
        actor.stats = ActorStats.fromNpc(npc);
        seedAutocalcStats(actor, npc, cell);
        actor.npcRecord = npc;
        actor.cellRef = ref;
        // OpenMW containerstore.cpp:709-718 @ f4bec41 (fill): the
        // rolled template inventory becomes this actor's store entries.
        seedActorStore(actor.store, inv, npc, cell);
        // Retained merchant state (npc.cpp:317-320,:420 @ f4bec41
        // fill-once guard): a saved/planted store for this NPC id
        // overwrites the template seed instead of resurrecting it.
        restoreMerchantStore(actor, npc, cell);
        actor.storeSeeded = true;
        actor.spells = new Spells(npc.spells);
        cacheNpcGear(actor, cell, inv);
        if (actor.rangedWeaponObj != null && actor.rangedWeaponObj.model != null
            && !actor.rangedWeaponObj.model.isEmpty()) {
            if (firstPerson) {
                // FP: every weapon through PRT_Weapon on its attach
                // bone (npcanimation.cpp:959-960 @ f4bec41); bows
                // hang on Weapon Bone Left (weapontype.cpp:262).
                actor.heldRangedWrap = attachPart(PRT_WEAPON,
                    TexturePaths.normalizeMeshPath(actor.rangedWeaponObj.model),
                    weaponAttachBone(actor.rangedWeaponObj.weaponType),
                    placed, boneWorld, boneNodes);
            } else {
                actor.heldRangedWrap = attachPart(PRT_LHAND,
                    TexturePaths.normalizeMeshPath(actor.rangedWeaponObj.model), placed, boneWorld, boneNodes);
            }
        }
        if (actor.weaponObj != null && actor.weaponObj.model != null && !actor.weaponObj.model.isEmpty()) {
            actor.heldMeleeWrap = attachPart(PRT_WEAPON,
                TexturePaths.normalizeMeshPath(actor.weaponObj.model), placed, boneWorld, boneNodes);
        }
        actor.heldRangedShown = actor.weaponObj == null;
        applyHeldStance(actor);
        collectSkins(placed, actor.skins);
        // Upstream skin-to-skeleton term (RigGeometry::updateSkinToSkelMatrix):
        // inverse of the live chain world from the skeleton root down to
        // (excluding) each skin's root bone. Null when trivial.
        for (MeshInstance skinInst : actor.skins) {
            skinInst.skinToSkel = computeSkinToSkel(skinInst, skeleton);
        }
        if (firstPerson) {
            // FP placement: file inverse binds are authored against the
            // embedded skeleton; the plain skinT formula conjugates the
            // embedded-vs-live delta into a large displacement on the FP
            // skeleton. boneWorld * invBind (no skinT) places verts from
            // bone-local coords directly, exact at bind and rigid per bone.
            for (MeshInstance skinInst : actor.skins) {
                io.github.jvmmw.nif.SkinWeights w = skinInst.mesh == null ? null : skinInst.mesh.skinWeights;
                if (w == null) {
                    continue;
                }
                Matrix4[] ov = new Matrix4[w.boneCount];
                for (int b = 0; b < w.boneCount; b++) {
                    ov[b] = new Matrix4(w.inverseBind(b));
                }
                skinInst.fpInvBind = ov;
            }
        } else {
            // TP repair: same embedded-vs-live mismatch displaces racial
            // skins in TP (hidden under armor). Details live in
            // applyTpSkinRepairs (shared with refresh attaches):
            // hand-end skins bone-local, others anchored delta
            // overrides over the embedded authored placement. The
            // file inverse binds bake the EMBEDDED skeleton's delta
            // into every vertex; far from bind (death poses) that
            // error, times vertex height, rotates with the pose and
            // buries thin parts (restored torso under the dock).
            // Anchoring bounds the error to joint bend differences
            // between blended bones.
            try {
                SceneNode tpSkel = cloneTree(skeleton(defaultSkel));
                tpSkel.updateWorld(id);
                Map<String, Matrix4> tpBind = new HashMap<>();
                collectBones(tpSkel, tpBind, new HashMap<>());
                for (MeshInstance skinInst : actor.skins) {
                    applyTpSkinRepairs(skinInst, tpBind, actor.bindBoneWorld);
                }
            } catch (Exception e) {
                // TP skeleton unavailable: skins keep file inverse binds.
            }
        }
        if (firstPerson) {
            // FP base anim is xbase_anim.1st (npcanimation.cpp:499-502
            // @ f4bec41); its kf is meshes/xbase_anim.1st.kf.
            // Werewolf form has no base anim source (npcanimation.cpp:497-503 @ f4bec41);
            // its skeleton kf stands in (:525-526).
            addAnimSource(actor, werewolf ? smodel : XBASE_1ST);
        } else {
            if (!werewolf) {
                addAnimSource(actor, XBASE);
            }
            if (!defaultSkel.equals(XBASE)) {
                addAnimSource(actor, defaultSkel);
            }
            if (custom) {
                addAnimSource(actor, smodel);
            }
        }
        EsmRace race = cell.races.get(npc.race.toLowerCase(Locale.ROOT));
        float weight = 1f;
        float height = 1f;
        if (race != null) {
            weight = npc.female() ? race.femaleWeight : race.maleWeight;
            height = npc.female() ? race.femaleHeight : race.maleHeight;
        }
        float s = ref.scale;
        float sx = s * weight;
        float sy = s * weight;
        float sz = s * height;
        computeHalfExtents(actor, placed, sx, sy, sz);
        playIdle(actor);
        pose(actor, 0f);
        actors.add(actor);
        EsmTransforms.setActorLocal(placed.local, ref.pos, ref.rot[2], sx, sy, sz);
        copyPackages(actor, npc.packages);
        beginWander(actor, ref.pos, ref.rot[2], sx, sy, sz, activeDistance(actor), cell, false);
        actor.refKey = ref.takeKey();
        return placed;
    }

    /**
     * Autocalc spawn seeding (npc.cpp:354-369,412-413 @ f4bec41):
     * derived attributes, skills, and pools replace the zeroed
     * template copies for autocalc records only. Missing class or
     * race rows keep the template copies and person pool defaults
     * (fail-open). The combat/cast snapshot fallbacks key on
     * npc.autocalc and keep their 40/20/10 rows.
     */
    private static void seedAutocalcStats(NpcActor actor, EsmNpc npc, EsmFile.LoadedCell cell) {
        if (actor == null || actor.stats == null || actor.vitals == null || npc == null
                || !npc.autocalc || cell == null) {
            return;
        }
        io.github.jvmmw.esm.EsmClass clazz = npc.classId == null ? null
            : cell.classes.get(npc.classId.toLowerCase(Locale.ROOT));
        EsmRace race = npc.race == null ? null
            : cell.races.get(npc.race.toLowerCase(Locale.ROOT));
        if (clazz == null || race == null) {
            return;
        }
        Object gmst = cell.gmsts == null ? null : cell.gmsts.get("fnpcbasemagickamult");
        Float magickaMult = gmst instanceof Number number ? number.floatValue() : null;
        io.github.jvmmw.esm.TrainingRules.AutocalcStats derived =
            io.github.jvmmw.esm.TrainingRules.autocalcStats(
                npc, clazz, race, cell.skillsByIndex, magickaMult);
        for (int i = 0; i < derived.attributes().length && i < actor.stats.attributes.length; i++) {
            actor.stats.attributes[i].setBase(derived.attributes()[i]);
        }
        float[] skills = io.github.jvmmw.esm.TrainingRules.trainerSkillValues(
            npc, clazz, race, cell.skillsByIndex);
        for (int i = 0; i < skills.length && i < actor.stats.skills.length; i++) {
            actor.stats.skills[i].setBase(skills[i]);
        }
        actor.vitals.baseHealth = derived.health();
        actor.vitals.baseMagicka = derived.magicka();
        actor.vitals.baseFatigue = derived.fatigue();
        actor.vitals.restore();
    }

    public SceneNode buildCreature(EsmCreature crea, CellRef ref, EsmFile.LoadedCell cell) throws Exception {
        String mesh = TexturePaths.normalizeMeshPath(crea.model);
        String animationMesh = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        boolean animated = true;
        if (animationMesh.equals(mesh) && mesh.endsWith(".nif")) {
            animated = false;
        }
        NifSceneBuilder builder = loadNif(animationMesh);
        SceneNode skeleton = cloneTree(skeleton(animationMesh));
        SceneNode placed = new SceneNode();
        placed.name = crea.id;
        placed.actor = true;
        placed.addChild(skeleton);
        skeleton.updateWorld(id);
        Map<String, Matrix4> boneWorld = new HashMap<>();
        Map<String, SceneNode> boneNodes = new HashMap<>();
        collectBones(skeleton, boneWorld, boneNodes);
        builder.copyCreatureGeometry(boneWorld, placed, skeleton, ownedGpus);
        NpcActor actor = new NpcActor(placed, skeleton, boneNodes);
        actor.vitals = io.github.jvmmw.actor.ActorVitals.fromCreature(crea);
        actor.stats = ActorStats.fromCreature(crea);
        actor.creaRecord = crea;
        actor.cellRef = ref;
        actor.spells = new Spells(crea.spells);
        collectSkins(placed, actor.skins);
        attachCreatureGpuSkinning(actor.skins);
        if (crea.bipedal()) {
            addAnimSource(actor, XBASE);
        }
        if (animated) {
            addAnimSource(actor, animationMesh);
        }
        float s = ref.scale * crea.scale;
        computeHalfExtents(actor, placed, s, s, s);
        playIdle(actor);
        pose(actor, 0f);
        actors.add(actor);
        EsmTransforms.setActorLocal(placed.local, ref.pos, ref.rot[2], s, s, s);
        copyPackages(actor, crea.packages);
        beginWander(actor, ref.pos, ref.rot[2], s, s, s, activeDistance(actor), cell, crea.pureWater());
        actor.creature = true;
        actor.refKey = ref.takeKey();
        return placed;
    }

    /**
     * Attaches GPU skin bone buffers to a creature's skinned copies
     * (Batch AF W1): the same upload NPC/player parts get in
     * {@code NifSceneBuilder.uploadSkinned}, applied here because
     * {@code copyCreatureGeometry} uploads creature geometry CPU-only.
     * Behind the same {@code gpuSkinning} flag as the NPC/player path.
     * A skin over the 64-bone uniform cap, or with no valid extraction,
     * fails open: {@link MeshGpu#setSkinBones} leaves it unattached and
     * {@code pose} keeps its per-frame CPU reskin. On attach the VBO is
     * repacked with raw bind verts, which GPU draws blend over; a later
     * CPU tick is undone by {@code MeshInstance} on the next fed tick.
     */
    private static void attachCreatureGpuSkinning(List<MeshInstance> skins) {
        if (!gpuSkinningEnabled()) {
            return;
        }
        for (MeshInstance skin : skins) {
            if (skin.skinNif == null || skin.skinGeom == null || skin.mesh == null
                    || skin.bindVerts == null || skin.interleaved == null) {
                continue;
            }
            int n = skin.bindVerts.length / 3;
            if (n <= 0 || skin.interleaved.length < n * MeshGpu.STRIDE_FLOATS) {
                continue;
            }
            io.github.jvmmw.nif.SkinWeights weights =
                io.github.jvmmw.nif.SkinWeights.extract(skin.skinNif, skin.skinGeom, n);
            if (weights == null || !skin.mesh.setSkinBones(weights) || !skin.mesh.hasSkinBones()) {
                continue;
            }
            boolean hasNorms = skin.bindNorms != null && skin.bindNorms.length == n * 3;
            for (int i = 0; i < n; i++) {
                int o = i * MeshGpu.STRIDE_FLOATS;
                skin.interleaved[o] = skin.bindVerts[i * 3];
                skin.interleaved[o + 1] = skin.bindVerts[i * 3 + 1];
                skin.interleaved[o + 2] = skin.bindVerts[i * 3 + 2];
                if (hasNorms) {
                    skin.interleaved[o + 3] = skin.bindNorms[i * 3];
                    skin.interleaved[o + 4] = skin.bindNorms[i * 3 + 1];
                    skin.interleaved[o + 5] = skin.bindNorms[i * 3 + 2];
                } else {
                    skin.interleaved[o + 3] = 0f;
                    skin.interleaved[o + 4] = 1f;
                    skin.interleaved[o + 5] = 0f;
                }
            }
            skin.mesh.updateVertices(skin.interleaved);
        }
    }

    /**
     * Player body for third-person view: a bare racial body cloned from a
     * real NPC record's race, head, hair, and sex. Built through the same
     * path as placed NPCs, then detached from the actor list so packages
     * never drive it. The app positions and animates it every frame.
     */
    public SceneNode buildPlayerAvatar(EsmFile.LoadedCell cell) throws Exception {
        if (playerAvatar != null) {
            return playerAvatar.placed;
        }
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return null;
        }
        if (avatarSeedIds == null) {
            avatarSeedIds = new ArrayList<>();
            for (EsmObject item : autoEquip(template, cell)) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    avatarSeedIds.add(item.id.toLowerCase(Locale.ROOT));
                }
            }
        }
        return buildAvatar(cell, template, null);
    }

    /**
     * Player body dressed from an explicit worn set (save load): the worn
     * ids are the whole inventory, so auto-equip picks exactly them, one
     * per slot, instead of the template NPC's own carried gear. Callers
     * use this only with a non-empty worn set; an empty one falls back
     * to {@link #buildPlayerAvatar(EsmFile.LoadedCell)}.
     */
    public SceneNode buildPlayerAvatar(EsmFile.LoadedCell cell, java.util.Collection<String> wornIds)
        throws Exception {
        if (playerAvatar != null) {
            return playerAvatar.placed;
        }
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return null;
        }
        seedAvatarIds(template, cell);
        return buildAvatar(cell, template, avatarDressingIds(wornIds));
    }

    /**
     * Player body from the chargen identity: the synthetic template's
     * chosen race, sex, head, and hair replace the heuristic pick (the
     * fallback template still supplies any unchosen field and the
     * starting-clothes inventory the seed list derives from). Same
     * seed-once behaviour as {@link #buildPlayerAvatar(EsmFile.LoadedCell)}.
     */
    public SceneNode buildPlayerAvatar(EsmFile.LoadedCell cell, PlayerIdentity identity) throws Exception {
        if (playerAvatar != null) {
            return playerAvatar.placed;
        }
        EsmNpc template = syntheticPlayerTemplate(identity, pickAvatarTemplate(cell.npcs.values()));
        if (template == null) {
            return null;
        }
        seedAvatarIds(template, cell);
        return buildAvatar(cell, template, null);
    }

    /**
     * Re-dress the player body from the worn set, exactly as worn. Called
     * on equip/unequip; the old body's skinned meshes are disposed first.
     * The template's starting clothes enter only through the app seeding
     * them into the worn set at first build: filling empty slots from the
     * template here made unequipped starter clothing reappear on the body.
     */
    public SceneNode rebuildPlayerAvatar(EsmFile.LoadedCell cell, java.util.Collection<String> wornIds)
        throws Exception {
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return playerAvatar != null ? playerAvatar.placed : null;
        }
        if (avatarSeedIds == null) {
            avatarSeedIds = new ArrayList<>();
            for (EsmObject item : autoEquip(template, cell)) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    avatarSeedIds.add(item.id.toLowerCase(Locale.ROOT));
                }
            }
        }
        disposePlayerAvatar();
        return buildAvatar(cell, template, avatarDressingIds(wornIds));
    }

    /**
     * Re-dress the player body on the synthetic identity template: the
     * chosen head and hair ride through {@code buildAvatar}'s template
     * copy, and {@code build} re-runs auto-equip over the worn inventory
     * against that body — the buildPlayer unequipAll + autoEquip
     * analogue (mechanicsmanagerimp.cpp:241-246 @ f4bec41), so slot
     * losses such as beast-race boots fall out on the new race.
     * {@code avatarSeedIds} is seeded once per content generation
     * (cleared only by {@link #invalidatePlayerAvatarFor}), so the
     * worn-seed starting clothes survive race-change rebuilds.
     */
    public SceneNode rebuildPlayerAvatar(EsmFile.LoadedCell cell, PlayerIdentity identity,
                                         java.util.Collection<String> wornIds) throws Exception {
        EsmNpc template = syntheticPlayerTemplate(identity, pickAvatarTemplate(cell.npcs.values()));
        if (template == null) {
            return playerAvatar != null ? playerAvatar.placed : null;
        }
        seedAvatarIds(template, cell);
        disposePlayerAvatar();
        return buildAvatar(cell, template, avatarDressingIds(wornIds));
    }

    /** Seeds the starting-clothes list once, from this template's auto-equip. */
    private void seedAvatarIds(EsmNpc template, EsmFile.LoadedCell cell) {
        if (avatarSeedIds == null) {
            avatarSeedIds = new ArrayList<>();
            for (EsmObject item : autoEquip(template, cell)) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    avatarSeedIds.add(item.id.toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    /** The exact inventory a re-dress builds from: worn ids, lowercased, once each. */
    static List<String> avatarDressingIds(java.util.Collection<String> wornIds) {
        List<String> inventory = new ArrayList<>();
        if (wornIds != null) {
            for (String id : wornIds) {
                if (id == null || id.isEmpty()) {
                    continue;
                }
                String key = id.toLowerCase(Locale.ROOT);
                if (!inventory.contains(key)) {
                    inventory.add(key);
                }
            }
        }
        return inventory;
    }

    private void disposePlayerAvatar() {
        if (playerAvatar == null) {
            return;
        }
        playerAvatar.placed.removeFromParent();
        for (MeshInstance skin : playerAvatar.skins) {
            if (ownedGpus.remove(skin.mesh)) {
                skin.mesh.dispose();
            }
        }
        playerAvatar.skins.clear();
        playerAvatar = null;
    }

    public boolean playerAvatarBuilt() {
        return playerAvatar != null;
    }

    /** Starting gear the avatar is dressed in: seed clothes plus picked weapons. */
    public List<String> avatarSeedItemIds() {
        List<String> ids = new ArrayList<>();
        if (playerAvatar == null) {
            return ids;
        }
        if (avatarSeedIds != null) {
            ids.addAll(avatarSeedIds);
        }
        addSeedId(ids, playerAvatar.weaponObj);
        addSeedId(ids, playerAvatar.rangedWeaponObj);
        addSeedId(ids, playerAvatar.ammoObj);
        return ids;
    }

    private static void addSeedId(List<String> ids, EsmObject item) {
        if (item != null && item.id != null && !item.id.isEmpty()) {
            String id = item.id.toLowerCase(Locale.ROOT);
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
    }

    /** First-person viewmodel body (batch-next28), built like the third-person avatar but on the .1st skeleton. */
    private NpcActor firstPersonAvatar;
    private boolean firstPersonActive;

    public void setFirstPersonActive(boolean active) {
        firstPersonActive = active;
    }

    public boolean firstPersonAvatarBuilt() {
        return firstPersonAvatar != null;
    }

    /** Builds the first-person avatar once; returns its placed node or null. */
    public SceneNode buildFirstPersonAvatar(EsmFile.LoadedCell cell) throws Exception {
        if (firstPersonAvatar != null) {
            return firstPersonAvatar.placed;
        }
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return null;
        }
        if (avatarSeedIds == null) {
            avatarSeedIds = new ArrayList<>();
            for (EsmObject item : autoEquip(template, cell)) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    avatarSeedIds.add(item.id.toLowerCase(Locale.ROOT));
                }
            }
        }
        return buildAvatar(cell, template, null, true);
    }

    /** First-person body dressed from an explicit worn set (save load); see the third-person overload. */
    public SceneNode buildFirstPersonAvatar(EsmFile.LoadedCell cell, java.util.Collection<String> wornIds)
        throws Exception {
        if (firstPersonAvatar != null) {
            return firstPersonAvatar.placed;
        }
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return null;
        }
        seedAvatarIds(template, cell);
        return buildAvatar(cell, template, avatarDressingIds(wornIds), true);
    }

    /** Re-dresses the first-person body from the worn set (equip/unequip in FP). */
    public SceneNode rebuildFirstPersonAvatar(EsmFile.LoadedCell cell,
                                              java.util.Collection<String> wornIds)
        throws Exception {
        EsmNpc template = pickAvatarTemplate(cell.npcs.values());
        if (template == null) {
            return firstPersonAvatar != null ? firstPersonAvatar.placed : null;
        }
        if (avatarSeedIds == null) {
            avatarSeedIds = new ArrayList<>();
            for (EsmObject item : autoEquip(template, cell)) {
                if (item != null && item.id != null && !item.id.isEmpty()) {
                    avatarSeedIds.add(item.id.toLowerCase(Locale.ROOT));
                }
            }
        }
        disposeFirstPersonAvatar();
        return buildAvatar(cell, template, avatarDressingIds(wornIds), true);
    }

    /**
     * Re-dress the first-person body on a synthetic identity template
     * (the werewolf race swap; npcanimation.cpp:671 @ f4bec41 picks
     * race "werewolf" while the flag is set).
     */
    public SceneNode rebuildFirstPersonAvatar(EsmFile.LoadedCell cell, PlayerIdentity identity,
                                              java.util.Collection<String> wornIds)
        throws Exception {
        EsmNpc template = syntheticPlayerTemplate(identity, pickAvatarTemplate(cell.npcs.values()));
        if (template == null) {
            return firstPersonAvatar != null ? firstPersonAvatar.placed : null;
        }
        seedAvatarIds(template, cell);
        disposeFirstPersonAvatar();
        return buildAvatar(cell, template, avatarDressingIds(wornIds), true);
    }

    private void disposeFirstPersonAvatar() {
        if (firstPersonAvatar == null) {
            return;
        }
        firstPersonAvatar.placed.removeFromParent();
        for (MeshInstance skin : firstPersonAvatar.skins) {
            if (ownedGpus.remove(skin.mesh)) {
                skin.mesh.dispose();
            }
        }
        firstPersonAvatar.skins.clear();
        firstPersonAvatar = null;
    }

    /**
     * FP camera anchor in GL space: the {@code Camera} bone world
     * position, else {@code Head} (camera.cpp:346-369 @ f4bec41).
     * False when no FP avatar or bone exists yet.
     */
    public boolean firstPersonCameraAnchor(float[] out) {
        if (firstPersonAvatar == null || out == null || out.length < 3) {
            return false;
        }
        SceneNode node = firstPersonAvatar.boneNodes.get("camera");
        if (node == null) {
            node = firstPersonAvatar.boneNodes.get("head");
        }
        if (node == null) {
            return false;
        }
        out[0] = node.world.val[12];
        out[1] = node.world.val[13];
        out[2] = node.world.val[14];
        return true;
    }

    private SceneNode buildAvatar(EsmFile.LoadedCell cell, EsmNpc template, List<String> inventoryOverride)
        throws Exception {
        return buildAvatar(cell, template, inventoryOverride, false);
    }

    private SceneNode buildAvatar(EsmFile.LoadedCell cell, EsmNpc template, List<String> inventoryOverride,
                                  boolean firstPerson)
        throws Exception {
        EsmNpc npc = new EsmNpc();
        npc.id = "player";
        npc.name = "Player";
        npc.race = template.race;
        npc.head = template.head;
        npc.hair = template.hair;
        npc.flags = template.flags;
        npc.model = template.model;
        if (inventoryOverride != null) {
            npc.inventory.addAll(inventoryOverride);
        } else {
            npc.inventory.addAll(template.inventory);
            npc.inventoryCounts.putAll(template.inventoryCounts);
        }
        CellRef ref = new CellRef();
        ref.refId = "player";
        SceneNode placed = build(npc, ref, cell, firstPerson,
            !firstPerson && effectAggregate(playerEffects, MagicRules.EFFECT_VAMPIRISM) > 0f);
        for (int i = actors.size() - 1; i >= 0; i--) {
            if (actors.get(i).placed == placed) {
                NpcActor built = actors.remove(i);
                if (firstPerson) {
                    firstPersonAvatar = built;
                } else {
                    playerAvatar = built;
                }
                break;
            }
        }
        if (playerAvatar != null) {
            playerAvatar.hostile = false;
            playerAvatar.dead = false;
        }
        // Stamp the generation this build dressed under (the bind the
        // cell was parsed from); null headless stays fail-open.
        avatarContentStamp = ProbeContent.merged();
        if (firstPersonAvatar != null) {
            firstPersonAvatar.hostile = false;
            firstPersonAvatar.dead = false;
        }
        return placed;
    }

    /** Template record for the player body: a plain human male if there is one, else any male, else anyone. */
    static EsmNpc pickAvatarTemplate(java.util.Collection<EsmNpc> npcs) {
        EsmNpc anyMale = null;
        EsmNpc any = null;
        for (EsmNpc npc : npcs) {
            if (npc == null) {
                continue;
            }
            if (any == null) {
                any = npc;
            }
            if (!npc.female()) {
                if (anyMale == null) {
                    anyMale = npc;
                }
                String race = npc.race == null ? "" : npc.race.toLowerCase(Locale.ROOT);
                if (race.equals("imperial") || race.equals("nord") || race.equals("breton")
                    || race.equals("redguard") || race.equals("dunmer")) {
                    return npc;
                }
            }
        }
        return anyMale != null ? anyMale : any;
    }

    /** Synthetic player template from the identity alone; see the two-arg form. */
    public static EsmNpc syntheticPlayerTemplate(PlayerIdentity identity) {
        return syntheticPlayerTemplate(identity, null);
    }

    /**
     * Class-less synthetic template carrying the identity's chosen race,
     * sex, head, and hair (the fields setPlayerRace writes,
     * mechanicsmanagerimp.cpp:426-447 @ f4bec41) for {@code buildAvatar}
     * to copy onto the avatar body, so chosen head/hair ids win over
     * template defaults. Fields the identity has not chosen yet fall
     * back to the heuristic template, whose inventory also stands in as
     * the starting-clothes source until a Player record binds; the
     * fallback's model, class, and packages never carry over. A null
     * identity returns the fallback unchanged.
     */
    public static EsmNpc syntheticPlayerTemplate(PlayerIdentity identity, EsmNpc fallback) {
        if (identity == null) {
            return fallback;
        }
        EsmNpc template = new EsmNpc();
        template.id = "player";
        template.name = identity.name != null && !identity.name.isEmpty() ? identity.name : "Player";
        template.race = chosen(identity.raceId, fallback != null ? fallback.race : null);
        template.head = chosen(identity.headId, fallback != null ? fallback.head : null);
        template.hair = chosen(identity.hairId, fallback != null ? fallback.hair : null);
        template.flags = identity.female ? EsmNpc.FLAG_FEMALE : 0;
        template.classId = "";
        if (fallback != null) {
            template.inventory.addAll(fallback.inventory);
            template.inventoryCounts.putAll(fallback.inventoryCounts);
        }
        return template;
    }

    private static String chosen(String chosenId, String fallbackId) {
        if (chosenId != null && !chosenId.isEmpty()) {
            return chosenId;
        }
        return fallbackId != null ? fallbackId : "";
    }

    private boolean playerAirborne;
    private boolean playerSneakingPose;
    private boolean avatarJumpClip;

    /** Airborne state for the avatar jump clip (character.cpp:496-540 @ f4bec41). */
    public void setPlayerAirborne(boolean airborne) {
        playerAirborne = airborne;
    }

    /** Sneak stance for the avatar idle pose (character.cpp:255-256 @ f4bec41). */
    public void setPlayerSneaking(boolean sneaking) {
        playerSneakingPose = sneaking;
    }

    /** Drive the player body: feet in TES, facing yaw, walk or idle pose, one-shot swings. Hidden in first person. */
    public void updatePlayerAvatar(float dt, float feetX, float feetY, float feetZ,
                                   float yaw, float speed, boolean visible) {
        driveAvatar(playerAvatar, dt, feetX, feetY, feetZ, yaw, speed, visible);
    }

    /** Drive the first-person body with the same pose rules; only posed while FP is active. */
    public void updateFirstPersonAvatar(float dt, float feetX, float feetY, float feetZ,
                                        float yaw, float speed, boolean visible) {
        if (firstPersonAvatar != null && firstPersonActive) {
            driveAvatar(firstPersonAvatar, dt, feetX, feetY, feetZ, yaw, speed, visible);
        } else if (firstPersonAvatar != null && firstPersonAvatar.placed.visible) {
            firstPersonAvatar.placed.visible = false;
            firstPersonAvatar.placed.moved = true;
        }
    }

    private void driveAvatar(NpcActor actor, float dt, float feetX, float feetY, float feetZ,
                             float yaw, float speed, boolean visible) {
        if (actor == null) {
            return;
        }
        actor.placed.visible = visible;
        actor.tesPos[0] = feetX;
        actor.tesPos[1] = feetY;
        actor.tesPos[2] = feetZ;
        actor.yaw = yaw;
        boolean moving = speed > 1f && dt > 0f;
        actor.moving = moving;
        actor.walking = moving;
        actor.moved = moving ? speed * dt : 0f;
        // OpenMW character.cpp:496-540 @ f4bec41 (refreshJumpAnims): the
        // jump group owns the pose while airborne; weapon-group variants
        // (jump<group>) fall back to the plain group in Java.
        if (playerAirborne) {
            if (!avatarJumpClip && !actor.specialIdle && playGroup(actor, "jump")) {
                avatarJumpClip = true;
                actor.specialIdle = true;
                actor.playingWalk = false;
            }
        } else if (avatarJumpClip) {
            avatarJumpClip = false;
            if (actor.specialIdle) {
                actor.specialIdle = false;
                playIdle(actor);
            }
        }
        // Stationary sneak pose (idlesneak). Directional sneak walk clips
        // need a move direction this call does not carry yet.
        if (playerSneakingPose && !playerAirborne && !moving && !actor.specialIdle && !playerSwimming
            && (actor.idle == null || !"idlesneak".equals(actor.idle.group))) {
            playGroup(actor, "idlesneak");
        }
        syncWalkAnim(actor);
        if (actor.specialIdle && idleFinished(actor)) {
            actor.specialIdle = false;
            playIdle(actor);
        }
        if (actor.idle != null) {
            float animDt = walkAnimDt(actor, dt);
            float kfPrev = actor.idle.time;
            boolean kfWrapped = false;
            actor.idle.time += animDt;
            if (!actor.specialIdle) {
                float span = actor.idle.loopStop - actor.idle.loopStart;
                if (span > 0f && actor.idle.time >= actor.idle.loopStop) {
                    kfWrapped = true;
                    actor.idle.time = actor.idle.loopStart
                        + ((actor.idle.time - actor.idle.loopStart) % span);
                }
            }
            emitKfSounds(actor, kfPrev, kfWrapped);
            if (visible) {
                pose(actor, dt);
            }
        }
        EsmTransforms.setActorLocal(actor.placed.local, actor.tesPos, actor.yaw, actor.sx, actor.sy, actor.sz);
        actor.placed.moved = true;
        // pose() rewrote skeleton worlds relative to identity; refresh this
        // subtree from the parent now, since the cell builder's moved-pass
        // already ran this frame (placed NPCs get refreshed after posing).
        if (actor.placed.parent != null) {
            actor.placed.updateWorld(actor.placed.parent.world);
        }
        placeActorBound(actor);
    }

    /** Last player swing as weapon id:type:played group, for the F3 dump. */
    public String lastSwing = "-";

    /** Avatar that receives player animations: the FP body while FP is active, else the third-person body. */
    private NpcActor animAvatar() {
        return firstPersonActive && firstPersonAvatar != null ? firstPersonAvatar : playerAvatar;
    }

    /** Player swing clip on the avatar body. A null weapon means fists. */
    public void playerSwingAnim(EsmObject weapon, int attackType) {
        NpcActor actor = animAvatar();
        if (actor != null) {
            actor.weaponObj = weapon;
            actor.swingAnimSpeed = 0f;
            playAttackAnim(actor, attackType);
            String played = actor.idle != null && actor.idle.group != null
                ? actor.idle.group : "-";
            lastSwing = (weapon != null ? weapon.id : "-") + ":"
                + (weapon != null ? weapon.weaponType : -99) + ":" + played;
        }
    }

    /** Player wind-up segment on the avatar ({@code <type> start} to {@code <type> max attack}); sets the weapon-speed clip clock. */
    public void playerWindUpAnim(EsmObject weapon, int attackType) {
        NpcActor actor = animAvatar();
        if (actor == null) {
            return;
        }
        actor.weaponObj = weapon;
        String type = CombatRules.attackTypeName(attackType);
        String group = weapon != null ? CombatRules.weaponAnimGroup(weapon.weaponType) : "handtohand";
        boolean ok = playWindUpSegment(actor, group, type);
        if (!ok && !"handtohand".equals(group)) {
            ok = playWindUpSegment(actor, "handtohand", type);
        }
        if (ok) {
            actor.specialIdle = true;
        }
        actor.swingAnimSpeed = weapon != null && weapon.weaponSpeed > 0f ? weapon.weaponSpeed : 1f;
        lastSwing = (weapon != null ? weapon.id : "-") + ":windup:" + group;
    }

    /** Player release segment on the avatar (max attack to hit, entered by strength). */
    public void playerReleaseAnim(EsmObject weapon, int attackType, float strength) {
        NpcActor actor = animAvatar();
        if (actor == null) {
            return;
        }
        actor.weaponObj = weapon;
        String type = CombatRules.attackTypeName(attackType);
        String group = weapon != null ? CombatRules.weaponAnimGroup(weapon.weaponType) : "handtohand";
        if (!playReleaseSegment(actor, group, type, strength) && !"handtohand".equals(group)) {
            playReleaseSegment(actor, "handtohand", type, strength);
        }
    }

    /** Player follow segment on the avatar; clears the weapon-speed clip clock. */
    public void playerFollowAnim(EsmObject weapon, int attackType, float strength) {
        NpcActor actor = animAvatar();
        if (actor == null) {
            return;
        }
        actor.weaponObj = weapon;
        String type = CombatRules.attackTypeName(attackType);
        String group = weapon != null ? CombatRules.weaponAnimGroup(weapon.weaponType) : "handtohand";
        if (!playFollowSegment(actor, group, type, strength) && !"handtohand".equals(group)) {
            playFollowSegment(actor, "handtohand", type, strength);
        }
        actor.swingAnimSpeed = 0f;
    }

    /** Current time inside {@code group} on the player avatar, or -1 when not playing it. */
    public float playerAnimTime(String group) {
        NpcActor actor = animAvatar();
        if (actor == null || actor.idle == null || group == null
                || !group.equalsIgnoreCase(actor.idle.group)) {
            return -1f;
        }
        return actor.idle.time;
    }

    /** Time of {@code <group>: <event>} on the player avatar's kf, or -1. */
    public float playerTextKeyTime(String group, String event) {
        NpcActor actor = animAvatar();
        return actor == null ? -1f : swingTextKeyTime(actor.kf, group, event);
    }

    /** The avatar's current clip reached its stop (release or follow segment end). */
    public boolean playerSwingAnimFinished() {
        NpcActor actor = animAvatar();
        return actor != null && idleFinished(actor);
    }

    /** Player bow or crossbow clip on the avatar body: draw on begin, follow-through on release. */
    public void playerRangedAnim(EsmObject weapon, boolean release) {
        NpcActor actor = animAvatar();
        if (actor != null) {
            actor.weaponObj = weapon;
            playRangedAnim(actor, weapon, release);
        }
    }

    /** Player cast clip on the avatar body, by the spell's first line range name. */
    public void playerCastAnim(String firstRange) {
        NpcActor actor = animAvatar();
        if (actor != null) {
            playCastAnim(actor, firstRange);
        }
    }

    /** Vitals of the actor built on this placed node, or null when not tracked here. */
    public io.github.jvmmw.actor.ActorVitals vitalsOf(SceneNode placed) {
        for (NpcActor actor : actors) {
            if (actor.placed == placed) {
                return actor.vitals;
            }
        }
        return null;
    }

    /** Vitals of the spawned actor built from this NPC record id, or null when untracked. */
    public io.github.jvmmw.actor.ActorVitals vitalsByNpcId(String npcId) {
        if (npcId == null) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (!actor.creature && actor.npcRecord != null && actor.npcRecord.id != null
                    && npcId.equalsIgnoreCase(actor.npcRecord.id)) {
                return actor.vitals;
            }
        }
        return null;
    }

    /** Camera feet in TES. Escort treats the id player as this point. */
    public void setPlayer(float x, float y, float z) {
        playerX = x;
        playerY = y;
        playerZ = z;
        playerKnown = true;
    }

    /** Player snapshot and horizontal facing (TES), handed in before each update. */
    public void setPlayerFighter(CombatRules.Fighter fighter, float fwdX, float fwdY) {
        playerFighter = fighter;
        playerFwdX = fwdX;
        playerFwdY = fwdY;
    }

    /** Player Willpower for target-side spell rolls, handed in beside the fighter snapshot. */
    public void setPlayerWillpower(float willpower) {
        playerWillpower = willpower;
    }

    /** Player vertical angle and swim or flight state for hit contact, handed in per frame. */
    public void setPlayerContactState(float verticalAngle, boolean swimmingOrFlying) {
        playerVerticalAngle = verticalAngle;
        // actorutil.cpp:26-30 @ f4bec41: swim or fly moves by the Z axis; levitation counts as flight.
        playerCanMoveByZ = swimmingOrFlying
            || effectAggregate(playerEffects, MagicRules.EFFECT_LEVITATE) > 0;
    }

    /** Player swimming state for the weapon and spell AI ratings, handed in per frame. */
    public void setPlayerSwimming(boolean swimming) {
        playerSwimming = swimming;
    }

    /** Player death for the greeting poll (actors.cpp:536 @ f4bec41), handed in per frame. */
    public void setPlayerDead(boolean dead) {
        playerDeadGreeting = dead;
    }

    /** Player werewolf form and claw multiplier global, handed in per frame. */
    public void setPlayerWerewolf(boolean werewolf, float clawMult) {
        playerWerewolf = werewolf;
        playerClawMult = clawMult;
    }

    /** Player pooled item instances and worn slots, owned by the app and shared by reference. */
    public void setPlayerItemState(java.util.Map<String, ItemInstance> items,
                                   java.util.Map<Integer, String> wornSlots) {
        if (items != null) {
            playerItems = items;
        }
        if (wornSlots != null) {
            playerWornSlots = wornSlots;
        }
    }

    /** Player state by exact unit (Phase 3); worn-set changes sync to the store. */
    public void setPlayerItemState(io.github.jvmmw.esm.ContainerStore store,
                                   java.util.Map<Integer, io.github.jvmmw.esm.ItemUnit> worn) {
        playerStore = store;
        if (worn != null) {
            playerWornUnits = worn;
        }
        if (store != null && worn != null) {
            store.setWornUnits(worn.values());
        }
    }

    /** True once when a worn-slot break changed the app's worn map. */
    public boolean consumePlayerWornChanged() {
        boolean changed = playerWornChanged;
        playerWornChanged = false;
        return changed;
    }

    /** Player sneak avoid-notice trains since the last drain. Clears on read. */
    public int drainSneakAvoidNotice() {
        int drained = pendingSneakAvoidNotice;
        pendingSneakAvoidNotice = 0;
        return drained;
    }

    /** Player striking-enchantment trains since the last drain. Clears on read. */
    public int drainEnchantStrikes() {
        int drained = pendingEnchantStrikes;
        pendingEnchantStrikes = 0;
        return drained;
    }

    /** Player modified skills, attributes, pools, and held state for enemy AI ratings, handed in per frame. */
    public void setPlayerRatingState(int[] skills, int[] attributes, float encumbrance, float capacity,
                                     float magickaCurrent, int drawState,
                                     boolean hasArmor, boolean hasWeapon) {
        playerSkills = skills;
        playerAttributes = attributes;
        playerEncumbrance = encumbrance;
        playerCapacity = capacity;
        playerMagickaCurrent = magickaCurrent;
        playerDrawState = drawState;
        playerHasArmor = hasArmor;
        playerHasWeapon = hasWeapon;
    }

    /** Player health damage from actor strikes since the last drain. Clears on read. */
    public float drainPlayerDamage() {
        float drained = pendingPlayerDamage;
        pendingPlayerDamage = 0f;
        return drained;
    }

    /** Per-strike (damage, fatigueDrained) player hits since the last drain. Clears on read. */
    public java.util.List<float[]> drainPlayerKnockdownStrikes() {
        java.util.List<float[]> drained = new java.util.ArrayList<>(pendingPlayerKnockdownStrikes);
        pendingPlayerKnockdownStrikes.clear();
        return drained;
    }

    /** Player magicka restored by spell absorption since the last drain. Clears on read. */
    public float drainPlayerMagicka() {
        float drained = pendingPlayerMagicka;
        pendingPlayerMagicka = 0f;
        return drained;
    }

    /** Player block fatigue from actor strikes since the last drain. Clears on read. */
    public float drainBlockFatigue() {
        float drained = pendingBlockFatigue;
        pendingBlockFatigue = 0f;
        return drained;
    }

    /** Player blocks since the last drain. Clears on read. */
    public int drainBlockHits() {
        int drained = pendingBlockHits;
        pendingBlockHits = 0;
        return drained;
    }

    /** Player armor hits since the last drain. Clears on read. */
    public int drainArmorHits() {
        int drained = pendingArmorHits;
        pendingArmorHits = 0;
        return drained;
    }

    /** Take the last player-arrow impact. False when none landed since the last drain. */
    public boolean drainShotResult() {
        if (!hasPendingShot) {
            return false;
        }
        hasPendingShot = false;
        return true;
    }

    /** Placed node of the last drained player-arrow impact. Read right after {@link #drainShotResult}. */
    public SceneNode shotResultTarget() {
        return pendingShotTarget;
    }

    /** Health damage of the last drained player-arrow impact. */
    public float shotResultDamage() {
        return pendingShotDamage;
    }

    /** Whether the last drained player arrow connected. */
    public boolean shotResultHit() {
        return pendingShotHit;
    }

    private void noteShotResult(SceneNode target, boolean hit, float damage) {
        hasPendingShot = true;
        pendingShotTarget = target;
        pendingShotHit = hit;
        pendingShotDamage = damage;
    }

    /** Take the last landed player bolt. False when none landed since the last drain. */
    public boolean drainSpellResult() {
        if (!hasPendingSpell) {
            return false;
        }
        hasPendingSpell = false;
        return true;
    }

    /** Placed node of the last drained player bolt. Read right after {@link #drainSpellResult}. */
    public SceneNode spellResultTarget() {
        return pendingSpellTarget;
    }

    private void noteSpellResult(SceneNode target) {
        hasPendingSpell = true;
        pendingSpellTarget = target;
    }

    /** How many placed actors the projectile step tests against. */
    int actorCount() {
        return actors.size();
    }

    /** Placed node of one tracked actor, for projectile box tests. */
    SceneNode actorPlacedAt(int index) {
        return actors.get(index).placed;
    }

    /** Whether one tracked actor still flies and fights (corpses do not catch arrows). */
    boolean actorLivingAt(int index) {
        return !actors.get(index).dead;
    }

    /**
     * Player hit box in GL space: the avatar body box when it stands, else
     * feet plus or minus the capsule radius and height. False until the
     * player place is known.
     */
    boolean fillPlayerBox(BoundingBox box) {
        if (playerAvatar != null && playerAvatar.placed != null) {
            box.inf();
            playerAvatar.placed.collectAabb(box);
            clampBoxToCapsule(box, playerAvatar);
            if (box.isValid()) {
                return true;
            }
        }
        if (!playerKnown) {
            return false;
        }
        box.min.set(playerX - BulletWorld.RADIUS, playerZ, -playerY - BulletWorld.RADIUS);
        box.max.set(playerX + BulletWorld.RADIUS, playerZ + BulletWorld.HEIGHT,
            -playerY + BulletWorld.RADIUS);
        return true;
    }

    /** Capsule-clamped hit box for the actor at index (projectile sweep). */
    boolean fillActorBox(int index, BoundingBox box) {
        if (index < 0 || index >= actors.size()) {
            return false;
        }
        NpcActor actor = actors.get(index);
        if (actor.placed == null) {
            return false;
        }
        box.inf();
        actor.placed.collectAabb(box);
        clampBoxToCapsule(box, actor);
        return box.isValid();
    }

    /** Every living actor goes passive and cooldowns clear. Player death respawn uses this. */
    public void clearHostiles() {
        for (NpcActor actor : actors) {
            actor.hostile = false;
            actor.combatTarget = null;
            actor.lastAttacker = null;
            actor.playerStruckMe = false;
            actor.hitAttemptOnPlayer = false;
            actor.fleeForced = false;
            actor.attackCooldownLeft = 0f;
            actor.castCooldownLeft = 0f;
        }
    }

    public void update(float dt, float hoursPassed, EsmFile.LoadedCell cell, PerspectiveCamera cam) {
        currentCell = cell;
        hoursPassedNow = hoursPassed;
        navBudget = 4;
        frameIndex++;
        helloPollTimer += dt;
        boolean helloPollDue =
            helloPollTimer >= io.github.jvmmw.actor.DetectionRules.GREETING_POLL_SECONDS;
        if (helloPollDue) {
            helloPollTimer = 0f;
        }
        updateSneaking(dt);
        int index = 0;
        Iterator<NpcActor> it = actors.iterator();
        while (it.hasNext()) {
            NpcActor actor = it.next();
            if (actor.dead) {
                tickWolfRunLoop(actor);
                if (actor.hullRegistered) {
                    BulletWorld.removeActorHull(actor.placed);
                    actor.hullRegistered = false;
                }
                actor.moving = false;
                if (actor.idle != null) {
                    // Hold the death clip's end pose. Unclamped time drifts
                    // past the stop key into the next groups baked into the
                    // same KF tracks, so the corpse keeps animating.
                    actor.idle.time = Math.min(actor.idle.time + dt, actor.idle.stopTime);
                    if (actorInView(actor, cam)) {
                        pose(actor, dt);
                    }
                }
                placeActorBound(actor);
                index++;
                continue;
            }
            spendHours(actor, hoursPassed, cell);
            if (DebugVars.balancedCombat) {
                actor.vitals.fatigue = Math.min(actor.vitals.baseFatigue, actor.vitals.fatigue + dt);
                actor.vitals.magicka = Math.min(actor.vitals.baseMagicka, actor.vitals.magicka + dt);
            }
            // Effect instances age beside regen, outside the Bullet gate,
            // so a poisoned actor waiting on collision still burns down.
            EffectInstances.tick(actor.effects, actor.vitals, actor.stats, dt, DebugVars.combat, combatRng,
                spellTypeOf, sunDamageScale());
            updateAwarenessTimer(actor, dt);
            tickActorRecharge(actor, dt);
            if (actor.stats != null) {
                actor.stats.tickKnockdown(dt);
            }
            EffectInstances.refreshEquipmentUnits(actor.effects, actor.stats, actorRef(actor),
                wornConstantEffects(actor, cell), cell.magicEffectsByIndex, combatRng);
            EffectInstances.refreshSpellStore(actor.effects, actor.stats, actorRef(actor),
                actorSpellStore(actor, cell), cell.magicEffectsByIndex, combatRng);
            if (actor.vitals.dead()) {
                kill(actor);
                if (actor.hullRegistered) {
                    BulletWorld.removeActorHull(actor.placed);
                    actor.hullRegistered = false;
                }
                placeActorBound(actor);
                index++;
                continue;
            }
            if (BulletWorld.readyAt(actor.tesPos[0], actor.tesPos[1])) {
                updateHostility(actor, dt);
                if (helloPollDue) {
                    updateGreetingState(actor);
                }
                if (actor.stats != null && actor.stats.getKnockedDown()) {
                    // KNOCKDOWN (character.cpp:2122-2123 @ f4bec41): a downed
                    // actor does not move, fight, or run packages; the timer
                    // ticked above is the get-up. Clearing knockdownPose on
                    // the standing branch re-arms the fall pose next episode.
                    // KNOCKOUT loop (character.cpp:425-426 @ f4bec41): while
                    // the knockout predicate holds, the pose loops instead
                    // of ending; restart it here when it finishes. The
                    // timer stand-in still ends the episode on its own
                    // schedule (see playKnockdownPose).
                    actor.knockdownPose = true;
                    actor.moving = false;
                    actor.walking = false;
                    actor.moved = 0f;
                    if (shouldRestartKnockoutPose(actor.specialIdle && idleFinished(actor),
                            actor.vitals.fatigue, actor.vitals.baseFatigue)) {
                        actor.knockdownPose = false;
                        playKnockdownPose(actor, true);
                    }
                } else {
                    actor.knockdownPose = false;
                    if (actorInCombat(actor)) {
                        combatStep(actor, dt, runScale(actor));
                    } else if (actor.arrestPending) {
                        arrestStep(actor, dt, runScale(actor));
                    } else {
                        wander(actor, dt, wanderScale(actor), cell);
                    }
                }
                tickWolfRunLoop(actor);
                if (needsFloor(actor, index, actorInView(actor, cam))) {
                    placeActorOnFloor(actor);
                }
                EsmTransforms.setActorLocal(actor.placed.local, actor.tesPos, actor.yaw, actor.sx, actor.sy, actor.sz);
                syncActorHull(actor, cell, cam);
            } else {
                tickWolfRunLoop(actor);
                if (actor.hullRegistered) {
                    BulletWorld.removeActorHull(actor.placed);
                    actor.hullRegistered = false;
                }
                actor.moving = false;
                actor.moved = 0f;
            }
            syncWalkAnim(actor);
            if (actor.specialIdle && (actor.walking || actor.moving) && !hitPoseLocked(actor)) {
                // Movement replaces the one-shot: dropping playingWalk makes
                // syncWalkAnim restart the walk clip next frame, instead of
                // gliding to the destination on the finished clip's end pose.
                // A playing hit flinch is exempt: it finishes through the
                // branch below, and syncWalkAnim's stale-clip net covers
                // the stop-before-next-frame hole either way.
                actor.specialIdle = false;
                actor.hitClip = false;
                actor.playingWalk = false;
            } else if (actor.specialIdle && idleFinished(actor)) {
                actor.specialIdle = false;
                playIdle(actor);
                actor.idleChosen = true;
                actor.idleLeft = actor.wanderDistance > 0 ? pause(0.2f, 0.6f) : pause(3f, 6f);
            }
            if (actor.wanderDistance <= 0 && actor.idleChosen && !actor.specialIdle && !actor.walking) {
                actor.idleLeft -= dt;
                if (actor.idleLeft <= 0f) {
                    actor.idleChosen = false;
                }
            }
            if (actor.bowHeld && (actor.walking || actor.moving || !actor.heldRangedShown || !actor.hostile)) {
                actor.bowHeld = false;
                if (!actor.specialIdle && !actor.walking && !actor.moving) {
                    playIdle(actor);
                }
            }
            if (!actor.bowHeld && !actor.specialIdle && !actor.walking && !actor.moving
                && actor.hostile && actor.heldRangedShown && !actor.creature
                && actor.rangedWeaponObj != null
                && (actor.rangedWeaponObj.weaponType == 9 || actor.rangedWeaponObj.weaponType == 10)) {
                // Bow (9) or crossbow (10) held aimed while standing hostile.
                if (playBowHold(actor, actor.rangedWeaponObj)) {
                    actor.bowHeld = true;
                    actor.specialIdle = true;
                }
            }
            rollStandingIdle(actor);
            boolean view = actorInView(actor, cam);
            if (actor.idle != null) {
                float animDt = walkAnimDt(actor, dt);
                float kfPrev = actor.idle.time;
                boolean kfWrapped = false;
                actor.idle.time += animDt;
                if (!actor.specialIdle || actor.bowHeld) {
                    float span = actor.idle.loopStop - actor.idle.loopStart;
                    if (span > 0f && actor.idle.time >= actor.idle.loopStop) {
                        kfWrapped = true;
                        actor.idle.time = actor.idle.loopStart
                            + ((actor.idle.time - actor.idle.loopStart) % span);
                    }
                }
                emitKfSounds(actor, kfPrev, kfWrapped);
                if (view && (!actor.wasInView || skinThisFrame(actor, cam, index))) {
                    pose(actor, dt);
                } else if (actor.blendLeft > 0f) {
                    actor.blendLeft = Math.max(0f, actor.blendLeft - dt);
                }
            }
            if (view) {
                actor.placed.moved = true;
            }
            actor.wasInView = view;
            placeActorBound(actor);
            index++;
        }
    }

    /**
     * Pooled fallback instance for one record on one actor; created
     * untouched. Used only when {@link #unitFor} finds no store entry
     * for the object (unseeded actors), so seeded actors never pool.
     */
    private static ItemInstance instanceFor(NpcActor actor, EsmObject obj) {
        if (obj == null || obj.id == null) {
            return null;
        }
        String key = obj.id.toLowerCase(Locale.ROOT);
        ItemInstance inst = actor.itemInstances.get(key);
        if (inst == null) {
            inst = new ItemInstance(key, obj);
            actor.itemInstances.put(key, inst);
        } else {
            inst.obj = obj;
        }
        return inst;
    }

    /**
     * The exact store entry backing one actor object: the worn entry
     * for held or worn gear, else the first live entry for the record
     * ({@code ContainerStore::search}, containerstore.cpp:952-1028
     * @ f4bec41). Null when the store holds no such entry; callers
     * fall back to {@link #instanceFor} then.
     */
    private static ItemUnit unitFor(NpcActor actor, EsmObject obj) {
        if (actor == null || obj == null || obj.id == null) {
            return null;
        }
        if (obj == actor.weaponObj && actor.weaponUnit != null) {
            return actor.weaponUnit;
        }
        if (obj == actor.rangedWeaponObj && actor.rangedWeaponUnit != null) {
            return actor.rangedWeaponUnit;
        }
        if (obj == actor.selectedWeaponObj && actor.selectedWeaponUnit != null) {
            return actor.selectedWeaponUnit;
        }
        if (actor.armorBySlot != null) {
            for (ItemUnit worn : actor.armorBySlot.values()) {
                if (worn != null && worn.obj == obj) {
                    return worn;
                }
            }
        }
        return actor.store == null ? null : actor.store.search(obj.id);
    }

    /** OpenMW class.cpp:86-92 @ f4bec41 (getItemHealth): -1 reads as maximum; a null unit reads full. */
    private static int unitHealthCurrent(EsmObject obj, ItemUnit unit) {
        int max = CombatRules.maxItemHealth(obj);
        if (unit == null || unit.getCharge() == -1) {
            return max;
        }
        return unit.getCharge();
    }

    /** OpenMW class.cpp:94-104 @ f4bec41 (getItemNormalizedHealth): a zero maximum reads 0. */
    private static double unitHealthNormalized(EsmObject obj, ItemUnit unit) {
        int max = CombatRules.maxItemHealth(obj);
        if (max == 0) {
            return 0.0;
        }
        return (double) unitHealthCurrent(obj, unit) / (double) max;
    }

    /**
     * Actor half of OpenMW spellcasting.cpp:303-336 @ f4bec41 (the
     * charge window of CastSpell::cast(item)) on one store entry:
     * WhenUsed always pays, WhenStrikes pays only off projectiles,
     * first use lazily fills -1 to the maximum, and an insufficient
     * charge refuses without spending. Mirrors the player pooled form
     * in MagicRules (spendEnchantmentCharge) because CombatRules and
     * MagicRules carry no ItemUnit overload yet.
     */
    private static boolean spendUnitEnchantmentCharge(ItemUnit unit, EsmEnchantment enchantment,
                                                      EsmMagicEffect[] byIndex, int castCost,
                                                      boolean isProjectile) {
        return io.github.jvmmw.actor.EnchantmentChargeRules.spend(unit, enchantment, byIndex, castCost, isProjectile);
    }

    /** Enchantment record on a store entry's object in this cell, or null. */
    private static EsmEnchantment enchantmentOf(ItemUnit unit, EsmFile.LoadedCell cell) {
        if (unit == null || unit.obj == null || cell == null
            || unit.obj.enchantId == null || unit.obj.enchantId.isEmpty()) {
            return null;
        }
        return cell.enchants.get(unit.obj.enchantId.toLowerCase(Locale.ROOT));
    }

    /** Maximum enchantment charge for stacking and recharge (0 when unenchanted). */
    private static float enchantMaxCharge(ItemUnit unit, EsmFile.LoadedCell cell) {
        EsmEnchantment en = enchantmentOf(unit, cell);
        return en == null || cell == null ? 0f
            : MagicRules.enchantmentCharge(en, cell.magicEffectsByIndex);
    }

    /** Every worn entry: armor slots plus both held weapons and the selected weapon. */
    private static java.util.List<ItemUnit> wornUnitsOf(NpcActor actor) {
        java.util.List<ItemUnit> worn = new ArrayList<>();
        if (actor.armorBySlot != null) {
            for (ItemUnit unit : actor.armorBySlot.values()) {
                if (unit != null) {
                    worn.add(unit);
                }
            }
        }
        if (actor.weaponUnit != null) {
            worn.add(actor.weaponUnit);
        }
        if (actor.rangedWeaponUnit != null) {
            worn.add(actor.rangedWeaponUnit);
        }
        if (actor.selectedWeaponUnit != null) {
            worn.add(actor.selectedWeaponUnit);
        }
        return worn;
    }

    /** Sync the store's equipped set (inventorystore.cpp:547-565 @ f4bec41) after any worn change. */
    private static void syncActorWornUnits(NpcActor actor) {
        if (actor != null && actor.store != null) {
            actor.store.setWornUnits(wornUnitsOf(actor));
        }
    }

    /** Re-resolve worn unit refs against a transferred store (cell rebuild keeps). */
    private static void rebindWornUnits(NpcActor actor) {
        actor.weaponUnit = actor.weaponObj == null || actor.store == null
            ? null : actor.store.search(actor.weaponObj.id);
        actor.rangedWeaponUnit = actor.rangedWeaponObj == null || actor.store == null
            ? null : actor.store.search(actor.rangedWeaponObj.id);
        actor.selectedWeaponUnit = actor.selectedWeaponObj == null || actor.store == null
            ? null : actor.store.search(actor.selectedWeaponObj.id);
        Map<Integer, ItemUnit> armor = new HashMap<>();
        if (actor.armorBySlot != null && actor.store != null) {
            for (Map.Entry<Integer, ItemUnit> slot : actor.armorBySlot.entrySet()) {
                EsmObject obj = slot.getValue() == null ? null : slot.getValue().obj;
                if (obj != null) {
                    for (ItemUnit entry : actor.store.liveEntries()) {
                        if (entry.obj == obj) {
                            armor.put(slot.getKey(), entry);
                            break;
                        }
                    }
                }
            }
        }
        actor.armorBySlot = armor;
        syncActorWornUnits(actor);
    }

    /**
     * OpenMW containerstore.cpp:606-622 @ f4bec41 (rechargeItems over
     * the actor store, timed tick in recharge.cpp:23-37 @ f4bec41),
     * then the pooled fallback entries that have no store entry.
     */
    private void tickActorRecharge(NpcActor actor, float dt) {
        if (currentCell != null && actor.store != null) {
            EsmFile.LoadedCell cell = currentCell;
            actor.store.rechargeItems(dt, unit -> enchantmentOf(unit, cell),
                unit -> enchantMaxCharge(unit, cell), MagicRules.MAGIC_ITEM_RECHARGE_PER_SECOND);
        }
        for (ItemInstance inst : actor.itemInstances.values()) {
            tickInstanceRecharge(inst, dt);
        }
    }

    /** Pooled instance for one player record; created untouched. */
    private ItemInstance playerInstanceFor(EsmObject obj) {
        if (obj == null || obj.id == null) {
            return null;
        }
        String key = obj.id.toLowerCase(Locale.ROOT);
        ItemInstance inst = playerItems.get(key);
        if (inst == null) {
            inst = new ItemInstance(key, obj);
            playerItems.put(key, inst);
        } else {
            inst.obj = obj;
        }
        return inst;
    }

    /**
     * Normalized condition by lowercase record id over the worn
     * entries, for the record-keyed rating in CombatRules. Two worn
     * pieces of one record collapse to the last entry read; a
     * unit-keyed rating needs a CombatRules overload (not this file).
     */
    private static Map<String, Double> normalizedHealthOfWorn(NpcActor actor) {
        Map<String, Double> out = new HashMap<>();
        if (actor.armorBySlot != null) {
            for (ItemUnit worn : actor.armorBySlot.values()) {
                if (worn != null && worn.obj != null) {
                    out.put(worn.recordId, unitHealthNormalized(worn.obj, worn));
                }
            }
        }
        return out;
    }

    /** Object view of the worn units plus their per-unit normalized health, for CombatRules.armorRating. */
    private static double armorRatingFor(NpcActor actor) {
        Map<Integer, EsmObject> objects = new HashMap<>();
        if (actor.armorBySlot != null) {
            for (Map.Entry<Integer, ItemUnit> slot : actor.armorBySlot.entrySet()) {
                if (slot.getValue() != null && slot.getValue().obj != null) {
                    objects.put(slot.getKey(), slot.getValue().obj);
                }
            }
        }
        return CombatRules.armorRating(objects, normalizedHealthOfWorn(actor));
    }

    private EsmObject playerWornObject(int slot) {
        io.github.jvmmw.esm.ItemUnit unit = playerWornUnits.get(slot);
        if (unit != null) {
            if (unit.obj != null) {
                return unit.obj;
            }
            return currentCell == null ? null : currentCell.objects.get(unit.recordId);
        }
        if (currentCell == null) {
            return null;
        }
        String id = playerWornSlots.get(slot);
        return id == null ? null : currentCell.objects.get(id.toLowerCase(Locale.ROOT));
    }

    /** Sync the store's equipped set after a player worn-slot break. */
    private void syncPlayerWornUnits() {
        if (playerStore != null) {
            playerStore.setWornUnits(playerWornUnits.values());
        }
    }

    private void unequipActorArmorSlot(NpcActor actor, int slot) {
        ItemUnit broken = actor.armorBySlot == null ? null : actor.armorBySlot.get(slot);
        actor.armorBySlot.remove(slot);
        actor.armorRating = armorRatingFor(actor);
        syncActorWornUnits(actor);
        if (slot == EquipRules.SLOT_CARRIED_LEFT) {
            actor.hasShield = false;
        }
        // Wear break at zero (combat/local.lua:182-192, combat.cpp:441-442
        // @ f4bec41): the piece leaves the body now, not at the next
        // cell rebuild. Player breaks already raise playerWornChanged
        // for the app-side avatar rebuild; NPC dressing refreshes here.
        refreshActorDressing(actor, slot, broken == null ? null : broken.obj);
    }

    /**
     * Re-dress one actor after a worn armor or shield piece broke at
     * zero. Upstream the unequip re-runs the inventory-store equip
     * visuals (inventorystore.cpp:547-565 @ f4bec41; the Lua break
     * unequips at globalcontroller.lua:29-32 @ f4bec41). Java NPC
     * dressing is built once, so the refresh hides the dressing nodes
     * captured for that equip slot at build time (the same hide a
     * weapon break applies to its held wrap) and re-attaches the
     * racial skin for part types the broken piece alone covered.
     * Robe and skirt priority reserves (ROBE_RESERVE) are not
     * re-derived: a broken robe leaves its reserve parts bare until
     * the next build. First-person bodies skip the skin re-attach;
     * the player first-person rebuild is the app-side path.
     */
    private void refreshActorDressing(NpcActor actor, int equipSlot, EsmObject broken) {
        List<SceneNode> nodes = actor.armorSlotNodes.remove(equipSlot);
        if (nodes != null) {
            for (SceneNode node : nodes) {
                node.visible = false;
                node.moved = true;
            }
        }
        if (broken == null || actor.npcRecord == null || currentCell == null
            || actor.placed.firstPerson || actor.bindBoneWorld == null) {
            return;
        }
        Set<Integer> covered = new HashSet<>();
        if (actor.armorBySlot != null) {
            for (ItemUnit unit : actor.armorBySlot.values()) {
                if (unit != null && unit.obj != null) {
                    for (EsmPartRef ref : unit.obj.parts) {
                        covered.add(ref.part);
                    }
                }
            }
        }
        Map<String, Matrix4> refreshTpBind = null;
        for (int part : skinPartsToRestore(broken, covered, actor.skinPartsShown)) {
            EsmBodyPart skin = racialSkin(actor.npcRecord, currentCell, false)[part];
            if (skin == null || skin.model.isEmpty()) {
                continue;
            }
            int skinsBeforeRestore = actor.skins.size();
            try {
                attachPart(part, TexturePaths.normalizeMeshPath(skin.model), actor.placed,
                    actor.bindBoneWorld, actor.boneNodes);
            } catch (Exception e) {
                continue;
            }
            actor.skinPartsShown.add(part);
            // Register the fresh skin meshes for posing, as build does
            // with collectSkins after its attaches.
            List<MeshInstance> all = new ArrayList<>();
            collectSkins(actor.placed, all);
            for (MeshInstance inst : all) {
                if (!actor.skins.contains(inst)) {
                    // Build computes skinToSkel for every skin; a
                    // refresh-attached skin without it poses displaced
                    // (the restored torso vanished from the body).
                    inst.skinToSkel = computeSkinToSkel(inst, actor.skeleton);
                    // Build applies TP skin repairs to every skin;
                    // refresh attaches must too, or restored pieces
                    // pose with raw file inverse binds (displaced at
                    // death/knockdown poses).
                    if (refreshTpBind == null) {
                        try {
                            SceneNode tpSkel = cloneTree(skeleton(defaultSkeletonPath(actor.npcRecord, currentCell)));
                            tpSkel.updateWorld(id);
                            refreshTpBind = new HashMap<>();
                            collectBones(tpSkel, refreshTpBind, new HashMap<>());
                        } catch (Exception e) {
                            refreshTpBind = Map.of();
                        }
                    }
                    applyTpSkinRepairs(inst, refreshTpBind, actor.bindBoneWorld);
                    actor.skins.add(inst);
                    // Pose once now: a corpse whose death pose finished
                    // (idle cleared) never re-poses, so the fresh skin
                    // would sit at bind/raw verts forever.
                    boolean gpuFed = inst.feedGpuSkinBones(actor.boneWorld);
                    if (!gpuFed) {
                        inst.skinBones16 = null;
                        inst.reskin(actor.boneWorld);
                    }
                }
            }
        }
    }

    /**
     * Corpse-loot sync: the pane holds a copy store, so a take never
     * touches the dead actor's worn state. Match the taken record
     * against the actor's worn slots/weapons, drop the dressing (same
     * hide a wear-break applies), and step the actor store down so
     * saves and reloads agree with the pane.
     */
    public void onCorpseLootTaken(SceneNode placedNode, EsmObject obj, String recordId, int count) {
        if (placedNode == null || obj == null) {
            return;
        }
        NpcActor actor = byPlaced(placedNode);
        boolean knockedDown = actor != null && actor.stats != null && actor.stats.getKnockedDown();
        if (actor == null || !lootSyncEligible(actor.dead, knockedDown)) {
            return;
        }
        Integer slot = null;
        if (actor.armorBySlot != null) {
            for (Map.Entry<Integer, ItemUnit> e : actor.armorBySlot.entrySet()) {
                if (sameRecord(e.getValue(), obj, recordId)) {
                    slot = e.getKey();
                    break;
                }
            }
        }
        if (slot != null) {
            unequipActorArmorSlot(actor, slot);
        }
        if (sameRecordObj(actor.weaponObj, obj)) {
            actor.weaponObj = null;
            actor.weaponUnit = null;
            if (actor.heldMeleeWrap != null) {
                actor.heldMeleeWrap.visible = false;
                actor.heldMeleeWrap.moved = true;
                actor.heldMeleeWrap = null;
            }
        }
        if (sameRecordObj(actor.rangedWeaponObj, obj)) {
            actor.rangedWeaponObj = null;
            actor.rangedWeaponUnit = null;
            if (actor.heldRangedWrap != null) {
                actor.heldRangedWrap.visible = false;
                actor.heldRangedWrap.moved = true;
                actor.heldRangedWrap = null;
            }
        }
        applyHeldStance(actor);
        if (actor.store != null && recordId != null && count > 0) {
            actor.store.remove(recordId, count);
        }
    }

    /** Loot sync applies to corpses and to knocked-out (still living) actors. */
    static boolean lootSyncEligible(boolean dead, boolean knockedDown) {
        return dead || knockedDown;
    }

    /**
     * Hand-end skins: every bone is hand, finger, or forearm, with at
     * least one hand/finger bone. Bare palm skins blend the forearm
     * bone at the wrist, so a hand/finger-only rule misses them; their
     * file inverse binds place verts displaced from the live wrist at
     * death poses, hidden under gauntlets while worn. Bone-local
     * placement (the FP path) keeps them on the hand at every pose.
     * Gauntlet armor shares this bone set and takes the same
     * placement, as it already does in FP. Pure forearm skins (wrist
     * and forearm pieces) keep the standard formula and repair.
     */
    static boolean isHandEndSkin(io.github.jvmmw.nif.SkinWeights w) {
        if (w == null || w.boneCount == 0) {
            return false;
        }
        boolean hasHandFinger = false;
        for (int b = 0; b < w.boneCount; b++) {
            String k = w.boneNameKey(b);
            if (isHandFingerBoneKey(k)) {
                hasHandFinger = true;
            } else if (!isArmEndBoneKey(k)) {
                return false;
            }
        }
        return hasHandFinger;
    }

    static boolean isHandFingerBoneKey(String k) {
        return k != null && (k.endsWith(" hand") || k.contains(" finger"));
    }

    /**
     * TP skin repairs (see the build branch comment): hand-end skins
     * take bone-local placement, other skins take the anchored delta
     * override over the embedded authored placement, and
     * single-bone non-identity skins without complete embedded/bind
     * worlds take the conjugation repair. Shared by build and by
     * refresh attaches, which previously skipped repairs entirely
     * (restored torso posed displaced at death poses).
     *
     * @param bindWorld the actor's own skeleton bind worlds (delta
     *     anchoring and bind placement)
     */
    private static void applyTpSkinRepairs(MeshInstance skinInst, Map<String, Matrix4> tpBind,
            Map<String, Matrix4> bindWorld) {
        io.github.jvmmw.nif.SkinWeights w = skinInst.mesh == null ? null : skinInst.mesh.skinWeights;
        if (w == null || tpBind == null) {
            return;
        }
        if (isHandEndSkin(w)) {
            Matrix4[] ov = new Matrix4[w.boneCount];
            for (int b = 0; b < w.boneCount; b++) {
                ov[b] = new Matrix4(w.inverseBind(b));
            }
            skinInst.fpInvBind = ov;
            return;
        }
        Matrix4 sT = w.skinMatrix();
        // Anchored delta override (fpInvBind slot, final = W * ov)
        // over RAW shape verts: ov = inv(bind) * Align * E * invBind,
        // so final = (W * inv(bind)) * (Align * E * invBind * v).
        // E * invBind is one constant across bones in a consistent
        // file (it absorbs skinT: E*invBind ~= inv(skinT) in the
        // embedded frame), so Align * E * invBind * v is ONE authored
        // placement in live-bind space — correct width/depth/height
        // (measured z 79..118 for the racial torso). Including
        // skinT again (earlier variant) permutes it a second time
        // and flaps the torso; the standard formula's live-bind
        // placement likewise mixes the embedded axis convention
        // (width/depth swapped, shifted by skinT). At bind the
        // anchored form reproduces the authored placement exactly;
        // far from bind each bone's delta rotates that single
        // point, bounding error by joint-bend differences.
        // Align frame-aligns the embedded skeleton (often
        // pelvis-origin, permuted axes) to live at the skin root.
        // Skipped when embedded or bind worlds are incomplete.
        Map<String, Matrix4> emb = embeddedBinds(skinInst.skinNif);
        if (emb != null && bindWorld != null) {
            Matrix4 align = null;
            try {
                io.github.jvmmw.nif.NifRecord skinRec = skinInst.skinNif.get(skinInst.skinGeom.skin);
                if (skinRec instanceof io.github.jvmmw.nif.NiSkinInstance skinNi) {
                    Object rootRec = skinInst.skinNif.get(skinNi.root);
                    if (rootRec instanceof io.github.jvmmw.nif.NifRecord rootRecord) {
                        String rootKey = rootRecord.nameKey();
                        Matrix4 eRoot = emb.get(rootKey);
                        Matrix4 bRoot = rootKey == null ? null : bindWorld.get(rootKey);
                        if (eRoot != null && bRoot != null) {
                            // Frame-difference gate: anchor only when
                            // the embedded root frame actually differs
                            // from live (racial mod skins: pelvis-origin
                            // and/or permuted axes). Files authored
                            // against the live frame (most clothing,
                            // head parts) already skin correctly with
                            // the standard formula; anchoring them
                            // against a walk-hit skeleton copy warps
                            // sleeves and floats heads.
                            Vector3 et = eRoot.getTranslation(new Vector3());
                            Vector3 bt = bRoot.getTranslation(new Vector3());
                            float rotDiff = 0f;
                            for (int i : new int[] {0, 1, 2, 4, 5, 6, 8, 9, 10}) {
                                rotDiff = Math.max(rotDiff, Math.abs(eRoot.val[i] - bRoot.val[i]));
                            }
                            if (et.dst(bt) > 10f || rotDiff > 0.1f) {
                                align = new Matrix4(bRoot).mul(new Matrix4(eRoot).inv());
                            }
                        }
                    }
                }
            } catch (Exception e) {
                align = null;
            }
            if (align != null) {
                // Consistency gate: E*invBind must be ONE constant
                // matrix across bones (true for the racial skin files;
                // clothing/armor files often embed a different or
                // partial skeleton, and anchoring those warps them).
                // Inconsistent files keep the standard formula.
                Matrix4[] anchored = new Matrix4[w.boneCount];
                boolean anchoredOk = true;
                Matrix4 c0 = null;
                for (int b = 0; b < w.boneCount; b++) {
                    String key = w.boneNameKey(b);
                    Matrix4 bw = key == null ? null : bindWorld.get(key);
                    Matrix4 eb = key == null ? null : emb.get(key);
                    if (bw == null || eb == null) {
                        anchoredOk = false;
                        break;
                    }
                    Matrix4 cb = new Matrix4(eb).mul(w.inverseBind(b));
                    if (c0 == null) {
                        c0 = cb;
                    } else {
                        for (int i = 0; i < 16; i++) {
                            float tol = i == 12 || i == 13 || i == 14 ? 1.0f : 0.05f;
                            if (Math.abs(cb.val[i] - c0.val[i]) > tol) {
                                anchoredOk = false;
                                break;
                            }
                        }
                        if (!anchoredOk) {
                            break;
                        }
                    }
                    anchored[b] = new Matrix4(bw).inv().mul(align).mul(cb);
                }
                if (anchoredOk) {
                    skinInst.fpInvBind = anchored;
                    return;
                }
            }
        }
        if (w.boneCount != 1) {
            return;
        }
        Matrix4 invSkinT = new Matrix4(sT).inv();
        Matrix4[] rep = new Matrix4[w.boneCount];
        boolean ok = true;
        for (int b = 0; b < w.boneCount; b++) {
            String key = w.boneNameKey(b);
            Matrix4 tb = key == null ? null : tpBind.get(key);
            if (tb == null) {
                ok = false;
                break;
            }
            rep[b] = new Matrix4(tb).inv().mul(invSkinT).mul(tb).mul(w.inverseBind(b));
        }
        if (ok) {
            skinInst.invBindRepair = rep;
        }
    }

    /**
     * Embedded skeleton bind worlds per skin file, composed straight
     * from the NIF records (raw locals — the same space the file
     * inverse binds and skinT live in). Identity-keyed cache.
     */
    private static final Map<io.github.jvmmw.nif.NifFile, Map<String, Matrix4>> EMBEDDED_BINDS =
        new java.util.IdentityHashMap<>();

    private static Map<String, Matrix4> embeddedBinds(io.github.jvmmw.nif.NifFile nif) {
        if (nif == null) {
            return null;
        }
        Map<String, Matrix4> hit = EMBEDDED_BINDS.get(nif);
        if (hit != null) {
            return hit;
        }
        try {
            Map<String, Matrix4> out = new HashMap<>();
            for (int idx : nif.roots) {
                io.github.jvmmw.nif.NifRecord rec = nif.get(idx);
                if (rec instanceof io.github.jvmmw.nif.NiAvObject av) {
                    walkEmbedded(nif, av, new Matrix4(), out);
                }
            }
            EMBEDDED_BINDS.put(nif, out);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static void walkEmbedded(io.github.jvmmw.nif.NifFile nif, io.github.jvmmw.nif.NiAvObject av,
            Matrix4 parent, Map<String, Matrix4> out) {
        Matrix4 local = new Matrix4();
        av.transform.toMatrix(local);
        Matrix4 world = new Matrix4(parent).mul(local);
        if (av.name != null && !av.name.isEmpty()) {
            out.putIfAbsent(av.nameKey(), world);
        }
        if (av instanceof io.github.jvmmw.nif.NiNode node) {
            if (av instanceof io.github.jvmmw.nif.NiSwitchNode sw) {
                if (!node.children.isEmpty()) {
                    int pick = Math.max(0, Math.min(sw.initialIndex, node.children.size() - 1));
                    io.github.jvmmw.nif.NifRecord rec = nif.get(node.children.get(pick));
                    if (rec instanceof io.github.jvmmw.nif.NiAvObject child) {
                        walkEmbedded(nif, child, world, out);
                    }
                }
            } else {
                for (int ci : node.children) {
                    io.github.jvmmw.nif.NifRecord rec = nif.get(ci);
                    if (rec instanceof io.github.jvmmw.nif.NiAvObject child) {
                        walkEmbedded(nif, child, world, out);
                    }
                }
            }
        }
    }

    static boolean isArmEndBoneKey(String k) {
        return k != null && (k.endsWith(" forearm") || isHandFingerBoneKey(k));
    }

    private static boolean sameRecordObj(EsmObject worn, EsmObject taken) {
        return worn != null && taken != null && worn.id != null && taken.id != null
            && worn.id.equalsIgnoreCase(taken.id);
    }

    private static boolean sameRecord(ItemUnit worn, EsmObject taken, String recordId) {
        if (worn == null || taken == null) {
            return false;
        }
        if (worn.obj == taken) {
            return true;
        }
        if (recordId != null && worn.recordId != null
                && worn.recordId.equalsIgnoreCase(recordId)) {
            return true;
        }
        return sameRecordObj(worn.obj, taken);
    }

    /**
     * Part types a broken piece frees: its own part refs that no
     * remaining worn piece covers and no skin fallback already shows.
     * Order follows the broken record, duplicates collapsed.
     */
    static List<Integer> skinPartsToRestore(EsmObject broken,
                                            java.util.Collection<Integer> coveredParts,
                                            java.util.Collection<Integer> shownSkinParts) {
        List<Integer> out = new ArrayList<>();
        if (broken == null || broken.parts == null) {
            return out;
        }
        for (EsmPartRef ref : broken.parts) {
            int part = ref.part;
            if (part < 0 || part >= PRT_COUNT || out.contains(part)) {
                continue;
            }
            if (coveredParts != null && coveredParts.contains(part)) {
                continue;
            }
            if (shownSkinParts != null && shownSkinParts.contains(part)) {
                continue;
            }
            out.add(part);
        }
        return out;
    }

    /** Identity snapshot of every node under root, for build-time slot diffs. */
    private static Set<SceneNode> snapshotNodes(SceneNode root) {
        Set<SceneNode> out = Collections.newSetFromMap(new IdentityHashMap<>());
        collectNodeSet(root, out);
        return out;
    }

    private static void collectNodeSet(SceneNode node, Set<SceneNode> out) {
        out.add(node);
        for (SceneNode child : node.children) {
            collectNodeSet(child, out);
        }
    }

    /** Topmost nodes under root that were absent from the snapshot. */
    private static List<SceneNode> newTopNodes(SceneNode root, Set<SceneNode> before) {
        List<SceneNode> out = new ArrayList<>();
        collectNewTopNodes(root, before, out);
        return out;
    }

    private static void collectNewTopNodes(SceneNode node, Set<SceneNode> before,
                                           List<SceneNode> out) {
        if (!before.contains(node)) {
            out.add(node);
            return;
        }
        for (SceneNode child : node.children) {
            collectNewTopNodes(child, before, out);
        }
    }

    /**
     * OpenMW combat.cpp:410-444 @ f4bec41 (reduceWeaponCondition):
     * wear one actor weapon from its post-adjust damage. True when
     * it broke at zero and unequipped.
     */
    private boolean wearActorWeapon(NpcActor actor, EsmObject weapon, double damageAfterAdjust, boolean hit) {
        if (actor == null || weapon == null || !CombatRules.hasItemHealth(weapon)) {
            return false;
        }
        ItemUnit unit = unitFor(actor, weapon);
        int worn;
        if (unit != null) {
            int current = unitHealthCurrent(weapon, unit);
            worn = CombatRules.reducedWeaponCondition(current, damageAfterAdjust, hit);
            unit.setCharge(worn);
        } else {
            ItemInstance inst = instanceFor(actor, weapon);
            int current = CombatRules.itemHealthCurrent(weapon, inst);
            worn = CombatRules.reducedWeaponCondition(current, damageAfterAdjust, hit);
            inst.charge = worn;
        }
        if (worn > 0) {
            return false;
        }
        if (weapon == actor.weaponObj) {
            actor.weaponObj = null;
            actor.weaponUnit = null;
            if (actor.heldMeleeWrap != null) {
                actor.heldMeleeWrap.visible = false;
                actor.heldMeleeWrap.moved = true;
            }
        }
        if (weapon == actor.rangedWeaponObj) {
            actor.rangedWeaponObj = null;
            actor.rangedWeaponUnit = null;
            actor.ammoObj = null;
            actor.ammoLeft = 0;
            actor.ammoItemId = "";
            if (actor.heldRangedWrap != null) {
                actor.heldRangedWrap.visible = false;
                actor.heldRangedWrap.moved = true;
            }
        }
        if (weapon == actor.selectedWeaponObj) {
            actor.selectedWeaponObj = null;
            actor.selectedWeaponUnit = null;
        }
        syncActorWornUnits(actor);
        return true;
    }

    /** Player half of reduceWeaponCondition; a break clears the worn slot. */
    private boolean wearPlayerWeapon(EsmObject weapon, double damageAfterAdjust, boolean hit) {
        if (weapon == null || !CombatRules.hasItemHealth(weapon)) {
            return false;
        }
        io.github.jvmmw.esm.ItemUnit held = playerWornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (held != null && held.recordId.equalsIgnoreCase(weapon.id)) {
            int unitCurrent = held.getCharge() == -1
                ? CombatRules.maxItemHealth(weapon) : held.getCharge();
            int unitWorn = CombatRules.reducedWeaponCondition(unitCurrent, damageAfterAdjust, hit);
            held.setCharge(unitWorn);
            if (unitWorn > 0) {
                return false;
            }
            EquipRules.unequipUnitSlot(playerWornUnits, EquipRules.SLOT_CARRIED_RIGHT);
            syncPlayerWornUnits();
            playerWornChanged = true;
            return true;
        }
        ItemInstance inst = playerInstanceFor(weapon);
        int current = CombatRules.itemHealthCurrent(weapon, inst);
        int worn = CombatRules.reducedWeaponCondition(current, damageAfterAdjust, hit);
        inst.charge = worn;
        if (worn > 0) {
            return false;
        }
        String heldId = playerWornSlots.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (heldId != null && heldId.equalsIgnoreCase(weapon.id)) {
            EquipRules.unequipSlot(playerWornSlots, EquipRules.SLOT_CARRIED_RIGHT);
            playerWornChanged = true;
        }
        return true;
    }

    /** OpenMW combat.cpp:150-156 @ f4bec41: shield wear on a blocking actor. */
    private void wearActorShield(NpcActor blocker, double damage) {
        ItemUnit shieldUnit = blocker.armorBySlot == null
            ? null : blocker.armorBySlot.get(EquipRules.SLOT_CARRIED_LEFT);
        if (shieldUnit == null || shieldUnit.obj == null || !blocker.hasShield) {
            return;
        }
        int current = unitHealthCurrent(shieldUnit.obj, shieldUnit);
        int worn = CombatRules.shieldWornCondition(current, damage);
        shieldUnit.setCharge(worn);
        if (worn == 0) {
            unequipActorArmorSlot(blocker, EquipRules.SLOT_CARRIED_LEFT);
        }
    }

    /** Player half of the shield wear; a break clears the worn slot. */
    private void wearPlayerShield(double damage) {
        io.github.jvmmw.esm.ItemUnit shieldUnit = playerWornUnits.get(EquipRules.SLOT_CARRIED_LEFT);
        if (shieldUnit != null && shieldUnit.obj != null
            && "ARMO".equals(shieldUnit.obj.rec) && shieldUnit.obj.armorType == EsmObject.ARMO_SHIELD) {
            int unitCurrent = shieldUnit.getCharge() == -1
                ? CombatRules.maxItemHealth(shieldUnit.obj) : shieldUnit.getCharge();
            int unitWorn = CombatRules.shieldWornCondition(unitCurrent, damage);
            shieldUnit.setCharge(unitWorn);
            if (unitWorn == 0) {
                EquipRules.unequipUnitSlot(playerWornUnits, EquipRules.SLOT_CARRIED_LEFT);
                syncPlayerWornUnits();
                playerWornChanged = true;
            }
            return;
        }
        EsmObject shield = playerWornObject(EquipRules.SLOT_CARRIED_LEFT);
        if (shield == null || !"ARMO".equals(shield.rec) || shield.armorType != EsmObject.ARMO_SHIELD) {
            return;
        }
        ItemInstance inst = playerInstanceFor(shield);
        int current = CombatRules.itemHealthCurrent(shield, inst);
        int worn = CombatRules.shieldWornCondition(current, damage);
        inst.charge = worn;
        if (worn == 0) {
            EquipRules.unequipSlot(playerWornSlots, EquipRules.SLOT_CARRIED_LEFT);
            playerWornChanged = true;
        }
    }

    /**
     * OpenMW combat/local.lua:178-206 @ f4bec41 (applyArmor): a
     * random worn piece takes the condition delta on a landed hit,
     * clamped to its record maximum, unequipped at zero.
     */
    private void wearActorArmor(NpcActor victim, double beforeArmor, double afterArmor) {
        if (victim == null) {
            return;
        }
        // combat/local.lua:178-193 @ f4bec41 (applyArmor) through
        // GearWearRules: weighted slot pick (no shield redistribution,
        // common.lua:36 default false) and the picked piece's wear via
        // WearRules; the unequip-at-zero side effect stays here.
        GearWearRules.ArmorWearOutcome outcome = GearWearRules.applyArmorWear(
            victim.armorBySlot, combatRng.nextInt(100), victim.hasShield, beforeArmor, afterArmor);
        if (outcome.unit() != null && outcome.result().conditionAfter() == 0) {
            unequipActorArmorSlot(victim, outcome.slot());
        } else if (outcome.result().applies()) {
            victim.armorRating = armorRatingFor(victim);
        }
    }

    /** Player half of the picked-piece armor wear. */
    private void wearPlayerArmor(double beforeArmor, double afterArmor) {
        int delta = CombatRules.armorWearDelta(beforeArmor, afterArmor);
        if (delta >= 0) {
            return;
        }
        boolean hasShield = playerFighter != null && playerFighter.hasShield;
        int slot = CombatRules.pickRandomArmorSlot(combatRng.nextInt(100), false, hasShield);
        EsmObject piece = playerWornObject(slot);
        if (piece == null || !"ARMO".equals(piece.rec)) {
            return;
        }
        io.github.jvmmw.esm.ItemUnit pieceUnit = playerWornUnits.get(slot);
        if (pieceUnit != null && pieceUnit.obj == piece) {
            int unitMax = CombatRules.maxItemHealth(piece);
            int unitCurrent = pieceUnit.getCharge() == -1 ? unitMax : pieceUnit.getCharge();
            int unitWorn = Math.max(0, Math.min(unitMax, unitCurrent + delta));
            pieceUnit.setCharge(unitWorn);
            if (unitWorn == 0) {
                EquipRules.unequipUnitSlot(playerWornUnits, slot);
                syncPlayerWornUnits();
                playerWornChanged = true;
            }
            return;
        }
        ItemInstance inst = playerInstanceFor(piece);
        int max = CombatRules.maxItemHealth(piece);
        int current = CombatRules.itemHealthCurrent(piece, inst);
        int worn = Math.max(0, Math.min(max, current + delta));
        inst.charge = worn;
        if (worn == 0) {
            EquipRules.unequipSlot(playerWornSlots, slot);
            playerWornChanged = true;
        }
    }

    /** OpenMW recharge.cpp:23-37 @ f4bec41: timed recharge over one pooled fallback instance. Store entries tick in tickActorRecharge. */
    private void tickInstanceRecharge(ItemInstance inst, float dt) {
        if (inst == null || inst.obj == null || currentCell == null
            || inst.obj.enchantId == null || inst.obj.enchantId.isEmpty()) {
            return;
        }
        EsmEnchantment en = currentCell.enchants.get(inst.obj.enchantId.toLowerCase(Locale.ROOT));
        if (en == null || (en.type != EsmEnchantment.WHEN_USED && en.type != EsmEnchantment.WHEN_STRIKES)) {
            return;
        }
        float max = MagicRules.enchantmentCharge(en, currentCell.magicEffectsByIndex);
        inst.enchantCharge = MagicRules.rechargedCharge(inst.enchantCharge, max, dt);
    }

    /** OpenMW creaturestats.cpp:657-664 @ f4bec41: the awareness seed expires every 5 seconds. */
    private static void updateAwarenessTimer(NpcActor actor, float dt) {
        actor.awarenessTimer += dt;
        if (actor.awarenessTimer >= 5f) {
            actor.awarenessTimer = 0f;
            actor.awarenessRoll = -1;
        }
    }

    /** OpenMW creaturestats.cpp:668-674 @ f4bec41: the cached per-observer roll, lazily drawn. */
    private int cachedAwarenessRoll(NpcActor actor) {
        if (actor.awarenessRoll < 0) {
            actor.awarenessRoll = combatRng.nextInt(100);
        }
        return actor.awarenessRoll;
    }

    /** OpenMW actorutil.cpp:38-43 @ f4bec41 (isTargetMagicallyHidden) for the player. */
    private boolean playerHidden() {
        return effectAggregate(playerEffects, MagicRules.EFFECT_INVISIBILITY) > 0
            || effectAggregate(playerEffects, MagicRules.EFFECT_CHAMELEON) >= 75;
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:1612-1683 @ f4bec41
     * (awarenessCheck) with the player as the sneaker. The moving
     * sneak animation has no Java state, so the stance stands in
     * for both stance and animation evidence.
     */
    private boolean awarenessOfPlayer(NpcActor observer, boolean useCache) {
        if (observer == null || playerFighter == null) {
            return true;
        }
        CombatRules.Fighter obs = snapshot(observer);
        boolean sneaking = CombatRules.isSneaking(playerSneakingPose, playerSneakingPose,
            BulletWorld.onGround, playerSwimming,
            effectAggregate(playerEffects, MagicRules.EFFECT_LEVITATE) > 0);
        int roll = useCache ? cachedAwarenessRoll(observer) : combatRng.nextInt(100);
        return CombatRules.awarenessCheck(observer.dead, true,
            sneaking, playerFighter.sneakSkill, playerFighter.agility, playerFighter.luck,
            playerFighter.fatigueTerm, playerFighter.chameleon, playerFighter.invisibility,
            true, BulletWorld.onGround, playerFighter.bootWeight,
            obs.sneakSkill, obs.agility, obs.luck,
            effectAggregate(observer.effects, MagicRules.EFFECT_BLIND), obs.fatigueTerm,
            playerX, playerY, playerZ,
            observer.tesPos[0], observer.tesPos[1], observer.tesPos[2],
            true, (float) Math.sin(observer.yaw), (float) Math.cos(observer.yaw), 0f,
            roll);
    }

    /**
     * Dialogue Detected condition for one NPC record (OpenMW
     * filter.cpp:660-662 @ f4bec41: awarenessCheck(player, actor)
     * with the cached roll). An unknown or unspawned record reads
     * detected, as a face-to-face talk target does.
     */
    public boolean playerDetectedBy(EsmNpc npc) {
        if (npc == null || npc.id == null) {
            return true;
        }
        for (NpcActor actor : actors) {
            if (!actor.creature && actor.npcRecord != null
                    && npc.id.equalsIgnoreCase(actor.npcRecord.id)) {
                return awarenessOfPlayer(actor, true);
            }
        }
        return true;
    }

    // ---- Crime seams (mechanicsmanagerimp.cpp @ f4bec41) ----

    /** Player-caused hit notification for assault/murder crime commits. */
    public interface CrimeListener {
        void onPlayerHit(String npcId, boolean wasHostile, boolean killed);
    }

    private CrimeListener crimeListener;
    private IntSupplier crimeBountySupplier = () -> 0;
    private java.util.function.Consumer<String> crimeAssignFn = id -> { };
    private java.util.function.Predicate<String> crimeCalmedFn = id -> false;
    private java.util.function.Consumer<String> crimeArrestFn = id -> { };

    public void setCrimeListener(CrimeListener listener) {
        crimeListener = listener;
    }

    public void setCrimeBountySupplier(IntSupplier supplier) {
        crimeBountySupplier = supplier == null ? () -> 0 : supplier;
    }

    /** Assigns a fresh crime id to a witness record (app witness store). */
    public void setCrimeAssignFn(java.util.function.Consumer<String> fn) {
        crimeAssignFn = fn == null ? id -> { } : fn;
    }

    /** True when the witness's crime memory has calmed (paid). */
    public void setCrimeCalmedFn(java.util.function.Predicate<String> fn) {
        crimeCalmedFn = fn == null ? id -> false : fn;
    }

    /** Fired when an arrest-pending guard reaches the player with line of sight. */
    public void setCrimeArrestFn(java.util.function.Consumer<String> fn) {
        crimeArrestFn = fn == null ? id -> { } : fn;
    }

    /** One live actor's crime-relevant snapshot for the app commitCrime adapter. */
    public record CrimeView(String id, EsmNpc npc, boolean creature, boolean dead,
                            boolean hostile, boolean follower, boolean knockedDown,
                            boolean guard, boolean arrestPending, int alarm, int disp,
                            int rating, float dist, boolean los, boolean awarenessOk) {
    }

    /**
     * Snapshots of actors within {@code radius} (3D centre distance)
     * of the player, for the crime witness gather
     * (mechanicsmanagerimp.cpp:1164-1170 @ f4bec41).
     */
    public java.util.List<CrimeView> crimeWitnessViews(float radius) {
        java.util.List<CrimeView> views = new java.util.ArrayList<>();
        if (!playerKnown) {
            return views;
        }
        for (NpcActor actor : actors) {
            float dx = actor.tesPos[0] - playerX;
            float dy = actor.tesPos[1] - playerY;
            float dz = actor.tesPos[2] - playerZ;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist > radius) {
                continue;
            }
            EsmNpc npc = actor.creature ? null : actor.npcRecord;
            int disp = 50;
            if (npc != null) {
                Integer derived = derivedDispositionFn == null ? null
                    : derivedDispositionFn.apply(npc);
                disp = derived != null ? derived
                    : npc.disposition >= 0 ? npc.disposition : 50;
            }
            float chestZ = actor.tesPos[2] + 64f * actor.sz;
            views.add(new CrimeView(
                npc == null || npc.id == null ? "" : npc.id.toLowerCase(Locale.ROOT),
                npc, actor.creature, actor.dead || actor.vitals.dead(), actor.hostile,
                isPlayerFollower(actor),
                actor.stats != null && actor.stats.getKnockedDown(),
                npc != null && "guard".equalsIgnoreCase(npc.classId == null ? "" : npc.classId),
                actor.arrestPending,
                npc != null && npc.aiAlarm >= 0 ? npc.aiAlarm : 0,
                disp,
                npc != null && npc.aiFight >= 0 ? npc.aiFight : 0,
                dist, !losBlockedNow(actor, chestZ), awarenessOfPlayer(actor, true)));
        }
        return views;
    }

    /** Turns the named NPC hostile (crime fight-engage / assault fallback). */
    public void setActorHostileById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        if (actor != null) {
            actor.hostile = true;
            actor.arrestPending = false;
        }
    }

    /** Clears crime-driven hostility for the named NPC (paid-calm tick). */
    public void calmActorById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        if (actor != null) {
            actor.hostile = false;
            actor.arrestPending = false;
            stopAttack(actor);
            actor.attackCooldownLeft = 0f;
        }
    }

    /** Live crime GMSTs for guard reactions (set per frame by the app). */
    private io.github.jvmmw.actor.CrimeRules.Gmsts crimeGmsts =
        io.github.jvmmw.actor.CrimeRules.Gmsts.VANILLA;

    public void setCrimeGmsts(io.github.jvmmw.actor.CrimeRules.Gmsts gmsts) {
        crimeGmsts = gmsts == null ? io.github.jvmmw.actor.CrimeRules.Gmsts.VANILLA : gmsts;
    }

    /** Live movement GMSTs for actor speeds (set per frame by the app). */
    private io.github.jvmmw.esm.MovementRules.Gmsts movementGmsts =
        io.github.jvmmw.esm.MovementRules.Gmsts.VANILLA;

    public void setMovementGmsts(io.github.jvmmw.esm.MovementRules.Gmsts gmsts) {
        movementGmsts = gmsts == null ? io.github.jvmmw.esm.MovementRules.Gmsts.VANILLA : gmsts;
    }

    /** notifyMurder (creaturestats.cpp:252-255 @ f4bec41): stamp the reported-murder flag. */
    public void setActorMurderedById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        if (actor != null) {
            actor.murdered = true;
        }
    }

    /** hasBeenMurdered read half (statsextensions.cpp:1137 @ f4bec41). */
    public boolean hasBeenMurderedById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        return actor != null && actor.murdered;
    }

    /** hasBeenMurdered clear half: OpOnMurder clears after reading. */
    public void clearHasBeenMurderedById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        if (actor != null) {
            actor.murdered = false;
        }
    }

    /**
     * Spawn-environment water flag for the say() swimming guard
     * (dialoguemanagerimp.cpp:632): Java tracks water at spawn, not
     * live immersion, so this is the available proxy.
     */
    public boolean actorSwimmingById(String npcId) {
        NpcActor actor = crimeActor(npcId);
        return actor != null && actor.water;
    }

    /**
     * First live actor placed under this ref id (script target string):
     * the placement ref id, else the NPC record id (unique placements
     * share it). Null when no such actor is spawned in this cell.
     */
    private NpcActor actorByRefId(String refId) {
        if (refId == null || refId.isEmpty()) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (actor.cellRef != null && refId.equalsIgnoreCase(actor.cellRef.refId)) {
                return actor;
            }
            if (actor.npcRecord != null && actor.npcRecord.id != null
                    && refId.equalsIgnoreCase(actor.npcRecord.id)) {
                return actor;
            }
        }
        return null;
    }

    /** True when an actor is spawned under this ref id (AI callback isActor). */
    public boolean hasActorByRefId(String refId) {
        return actorByRefId(refId) != null;
    }

    // Werewolf state per spawned NPC actor (npcstats.cpp:378-403 @ f4bec41).
    // Creatures never carry the flag, matching the isNpc guards upstream.

    public boolean actorWerewolf(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && !actor.creature && actor.stats.isWerewolf();
    }

    public void setActorWerewolf(String refId, boolean werewolf) {
        NpcActor actor = actorByRefId(refId);
        if (actor != null && !actor.creature) {
            boolean changed = actor.stats.isWerewolf() != werewolf;
            boolean hadWeapon = actor.weaponObj != null;
            actor.stats.setWerewolf(werewolf);
            if (changed && werewolf) {
                String id = io.github.jvmmw.esm.CombatSoundRules.werewolfEquipSound(
                    true, hadWeapon, currentCell == null ? null : currentCell.sounds, combatRng);
                if (!id.isEmpty()) {
                    playKfSound(id, actor);
                }
            }
        }
    }

    public int actorWerewolfKills(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor == null || actor.creature ? 0 : actor.stats.getWerewolfKills();
    }

    public void applyActorWerewolfAcrobatics(String refId, float acrobaticsWerewolfValue) {
        NpcActor actor = actorByRefId(refId);
        if (actor != null && !actor.creature) {
            actor.stats.applyWerewolfAcrobatics(acrobaticsWerewolfValue);
        }
    }

    /** Whether the actor under this scene node is a werewolf NPC (silver checks). */
    public boolean targetWerewolf(SceneNode placed) {
        if (placed == null) {
            return false;
        }
        for (NpcActor actor : actors) {
            if (actor.placed == placed) {
                return !actor.creature && actor.stats.isWerewolf();
            }
        }
        return false;
    }

    /** Transformation purge: drop temporary player instances (mechanicsmanagerimp.cpp:1973-1975 @ f4bec41). */
    public void purgePlayerTemporaryEffects() {
        EffectInstances.purgeTemporary(playerEffects, playerEffectStats);
    }

    /**
     * Stacks one script-driven package on the actor's list
     * (aiextensions.cpp stack calls @ f4bec41; AiSequence::stack appends).
     * Arming mirrors completeActive when the stack was empty, so a first
     * scripted package becomes the running front package this frame.
     */
    public void stackAiPackageByRefId(String refId, AiPackage pack, EsmFile.LoadedCell cell) {
        NpcActor actor = actorByRefId(refId);
        if (actor == null || pack == null || actor.dead) {
            return;
        }
        boolean wasEmpty = actor.packages.isEmpty();
        actor.packages.add(pack.copy());
        if (wasEmpty) {
            int distance = activeDistance(actor);
            actor.wanderDistance = distance;
            actor.walking = false;
            actor.travelWalk = false;
            actor.travelSettled = false;
            actor.followHeld = false;
            actor.escortTight = false;
            actor.escortWait = false;
            actor.escortHeld = false;
            actor.waypoints.clear();
            float[] spawn = new float[] { actor.spawnX, actor.spawnY, actor.spawnZ };
            actor.graph = needsWalkGraph(actor, distance) && !actor.water
                ? graphFor(cell, spawn) : PathgridGraph.NONE;
            actor.idleLeft = distance > 0 ? pause(0.5f, 1.5f) : 0f;
            armPackageTimer(actor);
        }
    }

    /**
     * Type id of the front package (GetCurrentAiPackage's last-run id,
     * aipackagetypeid.hpp:7-25 @ f4bec41), -1 for none. DIFFERS: upstream
     * records the last executed front package per tick; the front row read
     * here is that package between updates (scripts poll after update).
     */
    public int frontAiPackageTypeId(String refId) {
        NpcActor actor = actorByRefId(refId);
        if (actor == null || actor.packages.isEmpty()) {
            return -1;
        }
        return AiPackage.typeIdOf(actor.packages.get(0).kind);
    }

    /**
     * AiSequence::isPackageDone (aisequence.cpp:232 @ f4bec41): the mDone
     * flag reads true once the sequence empties. DIFFERS: an actor that
     * never had packages also reads done here (upstream starts false).
     */
    public boolean aiPackageDoneByRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && actor.packages.isEmpty();
    }

    /** CreatureStats::isDead over the live actor (aiextensions.cpp:510 guard). */
    public boolean actorDeadByRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && (actor.dead || actor.vitals.dead());
    }

    /**
     * Death-animation-finished probe. DIFFERS: Java plays the death clip
     * one-shot at kill time with no completion flag, so dead reads
     * finished (GetCurrentAiPackage returns -1 during the clip).
     */
    public boolean actorDeathAnimFinishedByRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && actor.dead;
    }

    /**
     * Script combat-engage (mechanicsmanagerimp startCombat,
     * aiextensions.cpp:511 @ f4bec41; MechanicsManager::startCombat
     * mechanicsmanagerimp.cpp:1685-1730 @ f4bec41 stacks an AiCombat
     * on the given target). A player target turns the actor hostile;
     * an actor target becomes the non-player combat target.
     */
    public void startCombatByRefIds(String actorId, String targetId) {
        NpcActor actor = actorByRefId(actorId);
        if (actor == null || actor.dead || targetId == null) {
            return;
        }
        if ("player".equalsIgnoreCase(targetId)) {
            actor.hostile = true;
            actor.arrestPending = false;
            actor.combatTarget = null;
        } else {
            NpcActor target = actorByRefId(targetId);
            if (target != null && target != actor && !target.dead && !target.vitals.dead()) {
                actor.combatTarget = target;
                actor.arrestPending = false;
            }
        }
    }

    /** Script combat-stop (mechanicsmanagerimp stopCombat, aiextensions.cpp:524 @ f4bec41). */
    public void stopCombatByRefId(String actorId) {
        NpcActor actor = actorByRefId(actorId);
        if (actor == null) {
            return;
        }
        actor.hostile = false;
        actor.arrestPending = false;
        actor.combatTarget = null;
        actor.lastAttacker = null;
        actor.playerStruckMe = false;
        actor.hitAttemptOnPlayer = false;
        actor.fleeForced = false;
        stopAttack(actor);
        actor.attackCooldownLeft = 0f;
        actor.castCooldownLeft = 0f;
    }

    /** Combat target id for GetCombatTarget: the non-player target ref, "player" while hostile-vs-player, else "". */
    public String combatTargetByRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        if (actor == null || actor.dead) {
            return "";
        }
        if (actor.combatTarget != null && !actor.combatTarget.dead
                && !actor.combatTarget.vitals.dead()) {
            return combatRefId(actor.combatTarget);
        }
        return actor.hostile ? "player" : "";
    }

    /** Ref id of one actor for GetCombatTarget (placed name, else record id). */
    private static String combatRefId(NpcActor actor) {
        if (actor.placed != null && actor.placed.name != null && !actor.placed.name.isEmpty()) {
            return actor.placed.name;
        }
        if (actor.npcRecord != null && actor.npcRecord.id != null && !actor.npcRecord.id.isEmpty()) {
            return actor.npcRecord.id;
        }
        return actor.creaRecord != null && actor.creaRecord.id != null ? actor.creaRecord.id : "";
    }

    /** True while this actor fights anyone: the player (hostile) or a non-player combat target. */
    private boolean actorInCombat(NpcActor actor) {
        return actor.hostile || actor.combatTarget != null;
    }

    /**
     * Record a landed non-player hit and refresh the victim's target
     * (actorAttacked retaliation, mechanicsmanagerimp.cpp:1531-1555
     * @ f4bec41). Player hits keep their existing hostile path.
     */
    private void noteAttacker(NpcActor victim, NpcActor attacker) {
        if (victim == null || attacker == null || victim == attacker || victim.dead) {
            return;
        }
        victim.lastAttacker = attacker;
        refreshCombatTarget(victim);
    }

    /**
     * Re-choose this actor's combat target via HostileTargetRules:
     * last attacker first, then an already-engaged actor, then the
     * player, then the nearest remaining hostile. A player choice
     * clears the non-player target (the hostile flag owns that
     * fight); a non-player choice engages without touching hostile,
     * which stays the in-combat-with-the-player predicate.
     */
    private void refreshCombatTarget(NpcActor actor) {
        if (actor == null || actor.dead || actor.vitals.dead()) {
            if (actor != null) {
                actor.combatTarget = null;
            }
            return;
        }
        java.util.List<io.github.jvmmw.actor.HostileTargetRules.Candidate> candidates =
            new java.util.ArrayList<>();
        if (playerKnown) {
            float pdx = playerX - actor.tesPos[0];
            float pdy = playerY - actor.tesPos[1];
            float pdz = playerZ - actor.tesPos[2];
            candidates.add(new io.github.jvmmw.actor.HostileTargetRules.Candidate(
                "player", true,
                (float) Math.sqrt(pdx * pdx + pdy * pdy + pdz * pdz),
                false, false, actor.playerStruckMe && actor.lastAttacker == null, actor.hostile));
        }
        for (NpcActor other : actors) {
            // Only actors already bound to this fight are candidates: the
            // last attacker, an actor targeting me, or my current target.
            // Mere proximity never engages upstream (actors.cpp:720-730
            // @ f4bec41: spontaneous aggression is player-side only).
            if (other == actor || (other != actor.lastAttacker && other.combatTarget != actor
                    && actor.combatTarget != other)) {
                continue;
            }
            float dx = other.tesPos[0] - actor.tesPos[0];
            float dy = other.tesPos[1] - actor.tesPos[1];
            float dz = other.tesPos[2] - actor.tesPos[2];
            candidates.add(new io.github.jvmmw.actor.HostileTargetRules.Candidate(
                combatRefId(other), false,
                (float) Math.sqrt(dx * dx + dy * dy + dz * dz),
                other.dead || other.vitals.dead(), sidingWith(actor, other),
                other == actor.lastAttacker,
                other.combatTarget == actor || actor.combatTarget == other));
        }
        io.github.jvmmw.actor.HostileTargetRules.Candidate chosen =
            io.github.jvmmw.actor.HostileTargetRules.choose(combatRefId(actor), candidates);
        if (chosen == null || chosen.player) {
            actor.combatTarget = null;
            return;
        }
        NpcActor picked = null;
        for (NpcActor other : actors) {
            if (other != actor && combatRefId(other).equalsIgnoreCase(chosen.id)) {
                picked = other;
                break;
            }
        }
        actor.combatTarget = picked;
    }

    /**
     * Actors::getActorsSidingWith (actors.cpp:2125-2181 @ f4bec41),
     * local approximation: both follow the player, or one's front
     * follow/escort package targets the other.
     */
    private boolean sidingWith(NpcActor a, NpcActor b) {
        if (a == b) {
            return true;
        }
        if (isPlayerFollower(a) && isPlayerFollower(b)) {
            return true;
        }
        return followsActor(a, b) || followsActor(b, a);
    }

    private boolean followsActor(NpcActor follower, NpcActor leader) {
        if (follower.packages.isEmpty()) {
            return false;
        }
        AiPackage front = follower.packages.get(0);
        return (front.kind == AiPackage.Kind.FOLLOW || front.kind == AiPackage.Kind.ESCORT)
            && front.targetId != null && findFollowTarget(follower, front.targetId) == leader;
    }

    /** The actor's seeded inventory store by ref id, or null (container opcodes). */
    public ContainerStore storeForActorRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && actor.storeSeeded ? actor.store : null;
    }

    // Pickpocket victim reads (npc.cpp:869-898, pickpocketitemmodel.cpp
    // @ f4bec41): knocked-down state, combat-with-player state (the
    // combatTargetByRefId predicate), placed node, worn unit ids, and
    // the modified stats the detection roll reads.

    public boolean actorKnockedDown(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && !actor.creature && actor.stats.getKnockedDown();
    }

    public boolean actorInCombatWithPlayer(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor != null && actor.hostile && !actor.dead;
    }

    public SceneNode actorNodeForRefId(String refId) {
        NpcActor actor = actorByRefId(refId);
        return actor == null ? null : actor.placed;
    }


    /** Victim roll inputs {agility, luck, sneak, fatigue term} modified, or null. */
    public float[] actorPickpocketStats(String refId) {
        NpcActor actor = actorByRefId(refId);
        if (actor == null || actor.creature) {
            return null;
        }
        return new float[] {
            actor.stats.attributes[io.github.jvmmw.esm.CombatRules.ATTRIBUTE_AGILITY].getModified(),
            actor.stats.attributes[io.github.jvmmw.esm.CombatRules.ATTRIBUTE_LUCK].getModified(),
            actor.stats.skills[io.github.jvmmw.esm.CombatRules.SKILL_SNEAK].getModified(),
            actor.vitals == null ? 1f
                : (float) io.github.jvmmw.esm.CombatRules.fatigueTerm(
                    actor.vitals.fatigue, actor.vitals.baseFatigue),
        };
    }

    /** Scripted item units across live actor inventories (localscripts.cpp @ f4bec41). */
    public java.util.List<io.github.jvmmw.esm.ItemUnit> scriptedActorItems(EsmFile.LoadedCell cell) {
        java.util.List<io.github.jvmmw.esm.ItemUnit> out = new java.util.ArrayList<>();
        for (NpcActor actor : actors) {
            if (!actor.storeSeeded || actor.store == null) {
                continue;
            }
            for (io.github.jvmmw.esm.ItemUnit unit : actor.store.entries()) {
                String scriptId = unit.obj != null ? unit.obj.scriptId : null;
                if ((scriptId == null || scriptId.isEmpty()) && cell != null
                        && cell.objects != null && unit.recordId != null) {
                    io.github.jvmmw.esm.EsmObject obj = cell.objects.get(
                        unit.recordId.toLowerCase(java.util.Locale.ROOT));
                    scriptId = obj != null ? obj.scriptId : null;
                }
                if (scriptId != null && !scriptId.isEmpty()) {
                    out.add(unit);
                }
            }
        }
        return out;
    }

    private NpcActor crimeActor(String npcId) {
        if (npcId == null) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (!actor.creature && actor.npcRecord != null
                    && npcId.equalsIgnoreCase(actor.npcRecord.id)) {
                return actor;
            }
        }
        return null;
    }

    private void fireCrimeHit(NpcActor actor, boolean wasHostile) {
        if (crimeListener == null || actor.creature || actor.npcRecord == null
                || actor.npcRecord.id == null) {
            return;
        }
        crimeListener.onPlayerHit(actor.npcRecord.id, wasHostile, actor.vitals.dead());
    }

    /**
     * Bounded arrest chase (actors.cpp:1154-1169 pursuit half):
     * walk to the player through the follow pathing, strikes
     * suppressed; at AiPursue destTolerance range (100) with line
     * of sight, hand off to the arrest callback (dialogue). Stops
     * when the bounty is paid/zero or the player is gone.
     */
    private void arrestStep(NpcActor actor, float dt, float scale) {
        actor.moving = false;
        actor.moved = 0f;
        if (!playerKnown || crimeBountySupplier.getAsInt() <= 0) {
            actor.arrestPending = false;
            if (actor.walking) {
                beginStand(actor);
            }
            return;
        }
        float dx = playerX - actor.tesPos[0];
        float dy = playerY - actor.tesPos[1];
        float chestZ = actor.tesPos[2] + 64f * actor.sz;
        if (dx * dx + dy * dy <= 100f * 100f && !losBlockedNow(actor, chestZ)) {
            actor.arrestPending = false;
            if (actor.walking) {
                beginStand(actor);
            }
            crimeArrestFn.accept(actor.npcRecord == null ? "" : actor.npcRecord.id);
            return;
        }
        float adx = playerX - actor.followAimX;
        float ady = playerY - actor.followAimY;
        if (!actor.walking || adx * adx + ady * ady > 128f * 128f) {
            actor.followAimX = playerX;
            actor.followAimY = playerY;
            armWalkTo(actor, playerX, playerY, playerZ);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
    }

    /**
     * OpenMW mechanicsmanagerimp.cpp:1864-1909 @ f4bec41
     * (isAggressive) for the player target. When wired, derived
     * disposition comes from the app callback (stored base,
     * faction/race/personality/disease/weapon/charm identical to
     * barter, mechanicsmanagerimp.cpp:486-572 @ f4bec41); the
     * inline neutral-terms call remains the unwired fallback.
     * Werewolf/crime/bounty terms have no Java state. Accepted
     * divergence: the app callback's charm reads the first
     * record-id match, not this actor's own effects.
     */
    boolean actorIsAggressive(NpcActor actor, float aggroDist) {
        int fight;
        float dispBias = 0f;
        if (actor.creature) {
            // Absent AIDT reads the loadcrea.cpp:30 @ f4bec41 default (90).
            fight = actor.creaRecord != null
                ? io.github.jvmmw.actor.DetectionRules.effectiveCreatureFight(
                    actor.creaRecord.aiFight, actor.creaRecord.hasAidData)
                : io.github.jvmmw.actor.DetectionRules.CREATURE_DEFAULT_FIGHT;
        } else {
            // Absent AIDT reads the loadnpc.cpp:44 @ f4bec41 default (30).
            fight = io.github.jvmmw.actor.DetectionRules.effectiveNpcFight(
                actor.npcRecord != null ? actor.npcRecord.aiFight : -1);
            int base = actor.npcRecord != null && actor.npcRecord.disposition >= 0
                ? actor.npcRecord.disposition : 50;
            Integer derived = null;
            if (derivedDispositionFn != null && actor.npcRecord != null) {
                derived = derivedDispositionFn.apply(actor.npcRecord);
            }
            if (derived == null) {
                // Unwired fallback: neutral terms at the former push-channel
                // defaults (batch-next17 slice 3 deleted the dead channel).
                derived = BarterRules.derivedDisposition(base, 0, false, 40,
                    0f, 0, 0, false, false,
                    (float) effectAggregate(actor.effects, MagicRules.EFFECT_CHARM));
            }
            dispBias = CombatRules.fightDispositionBias(derived);
        }
        boolean calm = effectAggregate(actor.effects,
            actor.creature ? MagicRules.EFFECT_CALM_CREATURE : MagicRules.EFFECT_CALM_HUMANOID) > 0;
        return CombatRules.isAggressive(fight, CombatRules.fightDistanceBias(aggroDist), dispBias,
            calm, actor.hostile);
    }

    /** OpenMW actors.cpp:1921-1995 @ f4bec41 (updateSneaking), sight-eye HUD aside. */
    private void updateSneaking(float dt) {
        boolean sneaking = CombatRules.isSneaking(playerSneakingPose, playerSneakingPose,
            BulletWorld.onGround, playerSwimming,
            effectAggregate(playerEffects, MagicRules.EFFECT_LEVITATE) > 0);
        if (!sneaking || !playerKnown) {
            return;
        }
        if (sneakTimer >= CombatRules.SNEAK_USE_DELAY) {
            sneakTimer = 0f;
        }
        if (sneakTimer == 0f) {
            boolean avoidedNotice = false;
            for (NpcActor observer : actors) {
                if (observer.dead || isPlayerFollower(observer)) {
                    continue;
                }
                float dx = observer.tesPos[0] - playerX;
                float dy = observer.tesPos[1] - playerY;
                float dz = observer.tesPos[2] - (playerZ + 64f);
                float distSq = dx * dx + dy * dy + dz * dz;
                if (distSq > CombatRules.SNEAK_USE_DIST * CombatRules.SNEAK_USE_DIST) {
                    continue;
                }
                float chestZ = observer.tesPos[2] + 64f * observer.sz;
                if (losBlockedNow(observer, chestZ)) {
                    continue;
                }
                if (awarenessOfPlayer(observer, true)) {
                    avoidedNotice = false;
                    break;
                }
                avoidedNotice = true;
            }
            if (sneakSkillTimer >= CombatRules.SNEAK_USE_DELAY) {
                sneakSkillTimer = 0f;
            }
            if (avoidedNotice && sneakSkillTimer == 0f) {
                pendingSneakAvoidNotice++;
            }
        }
        sneakTimer += dt;
        sneakSkillTimer += dt;
    }

    /**
     * OpenMW actors.cpp:614-777 @ f4bec41 (engageCombat) against
     * the player: hidden targets never engage, aggression reads
     * fight plus distance and disposition bias, then line of sight
     * and the cached awareness roll decide. Scans tick on the 1s
     * engage timer (actor.hpp:77 @ f4bec41). The leash de-aggro
     * stays as a Java divergence: OpenMW ends combat through
     * canFight and the package sequence instead.
     */
    private void updateHostility(NpcActor actor, float dt) {
        if (!playerKnown) {
            return;
        }
        float dx = playerX - actor.tesPos[0];
        float dy = playerY - actor.tesPos[1];
        float d2 = dx * dx + dy * dy;
        // Non-player target (HostileTargetRules): a dead target drops
        // back to the player scan below; a live one owns the leash
        // instead of the player distance (engageCombat pair scan,
        // actors.cpp:1601-1609 @ f4bec41).
        if (actor.combatTarget != null) {
            NpcActor target = actor.combatTarget;
            if (target.dead || target.vitals.dead()) {
                actor.combatTarget = null;
                if (actor.lastAttacker == target) {
                    actor.lastAttacker = null;
                }
                refreshCombatTarget(actor);
                if (actor.combatTarget != null) {
                    return;
                }
            } else {
                float tdx = target.tesPos[0] - actor.tesPos[0];
                float tdy = target.tesPos[1] - actor.tesPos[1];
                if (!io.github.jvmmw.actor.DetectionRules.withinLeash(tdx * tdx + tdy * tdy)) {
                    actor.combatTarget = null;
                    actor.lastAttacker = null;
                    stopAttack(actor);
                    actor.attackCooldownLeft = 0f;
                    if (actor.walking) {
                        beginStand(actor);
                    }
                }
                return;
            }
        }
        if (actor.hostile) {
            if (!io.github.jvmmw.actor.DetectionRules.withinLeash(d2)) {
                actor.hostile = false;
                stopAttack(actor);
                actor.attackCooldownLeft = 0f;
                if (actor.walking) {
                    beginStand(actor);
                }
            }
            return;
        }
        if (actor.engageTimer == null) {
            actor.engageTimer = new DeviatingPeriodicTimer(1.0f, 0.25f,
                DeviatingPeriodicTimer.deviate(0f, 0.25f, combatRng));
        }
        if (actor.engageTimer.update(dt, combatRng) != DeviatingPeriodicTimer.Status.ELAPSED) {
            return;
        }
        if (playerHidden()) {
            return;
        }
        // engageCombat processing gate (actors.cpp:627-631 @ f4bec41):
        // squared 3D distance past the live range never engages.
        float pdz = playerZ - actor.tesPos[2];
        if (!io.github.jvmmw.actor.DetectionRules.withinProcessingRange(
                d2 + pdz * pdz, processingRange())) {
            return;
        }
        // Guard crime reaction (actors.cpp:1145-1172 @ f4bec41): a
        // guard who sees the player with a bounty either pursues to
        // arrest or attacks outright, and either sighting stamps a
        // fresh witness crime id (a previously calmed witness gets
        // the fresh id here, as upstream's calm-then-react order
        // leaves it). Calm-humanoid/werewolf terms have no Java
        // state here (calm aggregate absent, werewolf false); the
        // paid-calm tick owns clearing.
        if (DebugVars.crime && !actor.creature && !actor.arrestPending
                && actor.npcRecord != null
                && "guard".equalsIgnoreCase(
                    actor.npcRecord.classId == null ? "" : actor.npcRecord.classId)
                && crimeBountySupplier.getAsInt() >= crimeGmsts.crimeThreshold()) {
            String guardId = actor.npcRecord.id;
            float guardChestZ = actor.tesPos[2] + 64f * actor.sz;
            boolean seen = !losBlockedNow(actor, guardChestZ)
                && awarenessOfPlayer(actor, true);
            io.github.jvmmw.actor.CrimeRules.GuardReaction reaction =
                io.github.jvmmw.actor.CrimeRules.guardReaction(crimeGmsts,
                    crimeBountySupplier.getAsInt(), seen);
            if (reaction == io.github.jvmmw.actor.CrimeRules.GuardReaction.COMBAT) {
                actor.hostile = true;
                refreshCombatTarget(actor);
                crimeAssignFn.accept(guardId);
                return;
            }
            if (reaction == io.github.jvmmw.actor.CrimeRules.GuardReaction.PURSUE) {
                crimeAssignFn.accept(guardId);
                actor.arrestPending = true;
            }
        }
        float dz = playerZ - actor.tesPos[2];
        float aggroDist = actorCanMoveByZ(actor) ? (float) Math.sqrt(d2)
            : (float) Math.sqrt(d2 + dz * dz);
        if (!actorIsAggressive(actor, aggroDist)) {
            return;
        }
        float chestZ = actor.tesPos[2] + 64f * actor.sz;
        if (losBlockedNow(actor, chestZ)) {
            return;
        }
        if (awarenessOfPlayer(actor, true)) {
            actor.hostile = true;
            // A landed attacker outranks the player (HostileTargetRules tier 1).
            refreshCombatTarget(actor);
        }
    }

    /**
     * Proximity greeting (actors.cpp:477-573 @ f4bec41), polled on the
     * shared 0.25s hello clock. Hard gates reset the actor's tracker
     * (actors.cpp:487-494 @ f4bec41): in combat (hostile or a
     * non-player target here), swimming, paralyzed, or a front
     * package outside Wander/Travel/None. The eligible verdict folds
     * the remaining upstream terms (actors.cpp:536-539 @ f4bec41):
     * player alive, not magically hidden, chest LOS, and the cached
     * awareness roll; the range test itself rides the tracker. On
     * the dispatch poll the app plays say("hello") through the
     * greeting listener. DIFFERS: the between-poll turn-to-player
     * and idle2 replay (actors.cpp:497-515 @ f4bec41) and GMST-fed
     * ranges stay unwired; vanilla GMST defaults ride instead.
     * Creatures never greet: they carry no AIDT hello setting here.
     */
    private void updateGreetingState(NpcActor actor) {
        if (!playerKnown) {
            return;
        }
        if (actor.greeting == null) {
            actor.greeting = new io.github.jvmmw.actor.DetectionRules.GreetingTracker();
        }
        if (actor.creature || actor.npcRecord == null || actor.dead
                || (actor.vitals != null && actor.vitals.dead())
                || actorInCombat(actor) || actor.arrestPending
                || actorSwimmingForAnim(actor)
                || effectAggregate(actor.effects, MagicRules.EFFECT_PARALYZE) > 0
                || !greetingPackageAllowed(actor)) {
            actor.greeting.reset();
            return;
        }
        float dx = playerX - actor.tesPos[0];
        float dy = playerY - actor.tesPos[1];
        float dz = playerZ - actor.tesPos[2];
        float distSq = dx * dx + dy * dy + dz * dz;
        float chestZ = actor.tesPos[2] + 64f * actor.sz;
        boolean eligible = !playerDeadGreeting && !playerHidden()
            && !losBlockedNow(actor, chestZ) && awarenessOfPlayer(actor, true);
        float helloRange = io.github.jvmmw.actor.DetectionRules.greetingDistance(
            io.github.jvmmw.actor.DetectionRules.effectiveNpcHello(actor.npcRecord.aiHello),
            io.github.jvmmw.actor.DetectionRules.GREET_DISTANCE_MULTIPLIER_DEFAULT);
        if (actor.greeting.updateTick(eligible, distSq, helloRange,
                io.github.jvmmw.actor.DetectionRules.GREET_DISTANCE_RESET_DEFAULT,
                io.github.jvmmw.actor.DetectionRules.greetingDurationTicks(
                    io.github.jvmmw.actor.DetectionRules.GREET_DURATION_DEFAULT_SECONDS))) {
            boolean said = greetingListener != null
                && greetingListener.onProximityGreeting(actor.cellRef, combatRefId(actor));
            actor.greeting.dispatchOutcome(said);
        }
    }

    /** Wander/Travel/None front packages admit greetings (actors.cpp:488-489 @ f4bec41). */
    private static boolean greetingPackageAllowed(NpcActor actor) {
        if (actor.packages.isEmpty()) {
            return true;
        }
        AiPackage.Kind kind = actor.packages.get(0).kind;
        return kind == AiPackage.Kind.WANDER || kind == AiPackage.Kind.TRAVEL;
    }

    /**
     * True when a shot fired from this actor's chest toward the target
     * chest ({@code tx, ty, tz} in GL coords) reaches it. The chest
     * segment alone can graze a building corner the arrow itself hits;
     * then the archer would stand and shoot the wall forever instead of
     * chasing around it.
     */
    private boolean shotClear(NpcActor actor, float chestZ, float tx, float ty, float tz) {
        float sx = actor.tesPos[0];
        float sy = chestZ;
        float sz = -actor.tesPos[1];
        float dx = tx - sx;
        float dy = ty - sy;
        float dz = tz - sz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) {
            return true;
        }
        float ux = dx / len;
        float uy = dy / len;
        float uz = dz / len;
        float frac = BulletWorld.projectileSweep(sx + ux * 48f, sy + uy * 48f, sz + uz * 48f,
            tx, ty, tz);
        return frac < 0f || frac > 0.95f;
    }

    /**
     * OpenMW aicombat.cpp:350-361 @ f4bec41 updateLOS: sight refreshes
     * on a 0.5s timer against the package target. The single cache
     * slot below is keyed by target identity (null = player): a target
     * switch refreshes at once, mirroring upstream's per-target
     * storage and per-pair physics LOS cache (mtphysics.cpp:681-696
     * @ f4bec41) instead of answering an actor-versus-actor sight
     * question with the cached player verdict. A dead target reads as
     * the player, as in combatStep. Player-sense callers (engage,
     * guard, arrest, sneak, flee-stop, crime witnesses) keep the
     * two-arg form; combat callers pass the combat foe.
     */
    private boolean losBlockedNow(NpcActor actor, float chestZ) {
        return losBlockedNow(actor, chestZ, null);
    }

    private boolean losBlockedNow(NpcActor actor, float chestZ, NpcActor target) {
        NpcActor foe = target != null && !target.dead && !target.vitals.dead() ? target : null;
        if (io.github.jvmmw.actor.DetectionRules.losRefreshDue(actor.losTarget == foe, actor.losTimer)) {
            float tx = foe == null ? playerX : foe.tesPos[0];
            float ty = foe == null ? playerZ + 64f : foe.tesPos[2] + 64f * foe.sz;
            float tz = foe == null ? -playerY : -foe.tesPos[1];
            actor.losBlocked = BulletWorld.blockedSegment(actor.tesPos[0], chestZ, -actor.tesPos[1],
                tx, ty, tz) || !shotClear(actor, chestZ, tx, ty, tz);
            actor.losTarget = foe;
            actor.losTimer = io.github.jvmmw.actor.DetectionRules.LOS_UPDATE_SECONDS;
            if (actor.losBlocked) {
                actor.losBlockedLeft = 2.5f;
            }
        }
        return actor.losBlocked;
    }

    /**
     * Effective stand-and-shoot clearance: sight segment and shot sweep
     * both reach the combat target, and after any recent blockage the
     * actor keeps closing to the action's stand-off range before
     * standing, so a corner graze does not leave him sniping at a wall.
     */
    private boolean standClear(NpcActor actor, float chestZ, float dist2, float strikeRange, float standoff) {
        if (dist2 <= strikeRange * strikeRange || dist2 > LEASH_RANGE * LEASH_RANGE) {
            return false;
        }
        if (losBlockedNow(actor, chestZ, actor.combatTarget)) {
            return false;
        }
        return actor.losBlockedLeft <= 0f || dist2 <= standoff * standoff;
    }

    /**
     * OpenMW aicombataction.cpp:162-249 @ f4bec41 prepareNextAction,
     * flee subset: the best available action's vanilla rating stands
     * against the flee rating. Actors never drink potions or use
     * enchanted items here (their float-max anti-flee ratings), and
     * no summoned-creature map exists yet, so those branches read
     * absent. NPCs only; updateFleeing gates creatures out before
     * calling.
     */
    private float antiFleeRating(NpcActor actor) {
        if (actor.selectedActionKind >= 0) {
            return actor.selectedAntiFleeRating;
        }
        float rating = 0f;
        if (actor.weaponObj != null) {
            rating = Math.max(rating, rateWeaponForFlee(actor, actor.weaponObj, null));
        }
        if (actor.rangedWeaponObj != null && actor.ammoLeft > 0) {
            rating = Math.max(rating, rateWeaponForFlee(actor, actor.rangedWeaponObj, actor.ammoObj));
        }
        if (actor.spells != null && !actor.spells.isEmpty() && currentCell != null) {
            EsmSpell spell = pickCastSpell(actor);
            if (spell != null) {
                rating = Math.max(rating, rateSpellForFlee(actor, spell));
            }
        }
        return rating;
    }

    private float rateWeaponForFlee(NpcActor actor, EsmObject weapon, EsmObject ammo) {
        boolean ranged = CombatRules.isRangedWeaponType(weapon.weaponType)
            || CombatRules.isThrownWeaponType(weapon.weaponType);
        boolean auto = actor.npcRecord == null || actor.npcRecord.autocalc;
        int idx = CombatRules.SKILL_HAND_TO_HAND;
        int weaponSkill = CombatRules.weaponSkillFor(weapon.weaponType);
        if (weaponSkill >= 0) {
            idx = weaponSkill;
        }
        int skill = auto ? (idx == CombatRules.SKILL_HAND_TO_HAND ? 10 : 20)
            : (int) actor.stats.modifiedSkill(idx);
        return CombatRules.vanillaRateWeaponAndAmmo(true, ranged,
            weapon.chopMax, weapon.slashMax, weapon.thrustMax,
            ammo != null, ammo != null ? ammo.chopMax : 0,
            skill, actor.armorRating, playerSwimming);
    }

    private float rateSpellForFlee(NpcActor actor, EsmSpell spell) {
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        fillSchoolScratch(actor);
        double willpower = npcWillpower(actor);
        double luck = npcLuck(actor);
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        double sound = effectAggregate(actor.effects, MagicRules.EFFECT_SOUND);
        double silence = effectAggregate(actor.effects, MagicRules.EFFECT_SILENCE);
        boolean powerReady = spell.type != EsmSpell.TYPE_POWER || actor.spells == null
            || actor.spells.canUsePower(spell.id, hoursPassedNow);
        // OpenMW getSpellSuccessChance defaults (spellutil.hpp:56-57):
        // capped at 100, magicka checked.
        double uncapped = MagicRules.uncappedCastChance(spell, mgefs, schoolScratch, willpower, luck,
            fatigueTerm, sound, silence, actor.vitals.magicka, true, powerReady);
        double chance = Math.max(0.0, Math.min(100.0, uncapped));
        return CombatRules.vanillaRateSpell(hasTargetLine(spell), chance, playerSwimming);
    }

    /**
     * Forced flee entry (aicombat.cpp:187-225 @ f4bec41): inside
     * attack, an actor that cannot fight its target stops attacking,
     * and against the player (or an actor siding with the player)
     * with a hit attempt already exchanged either way it flees
     * outright — ActionFlee replaces prepareNextAction, so neither
     * the flee rating decision nor the AIDT flee setting gates it.
     * {@code canFight} is reachability (aicombataction.cpp:428-505
     * @ f4bec41: hidden, water mediums, attack distance, levitation,
     * terrain), supplied here by canFightNow; it is not health,
     * weapon, or paralysis state (paralyzed or knocked-down actors
     * return before this point upstream, aicombat.cpp:184 @ f4bec41,
     * and Java knocked-down actors never reach combatStep). The
     * player-side target is unconditional in this step: updateFleeing
     * always flees the player. Remainder: upstream records are
     * preset at combat start on the crime and guard paths
     * (mechanicsmanagerimp.cpp:1457,1738; actors.cpp:1166 @ f4bec41);
     * Java records landed exchanges instead (hitAttemptOnPlayer,
     * playerStruckMe). The no-exchange branch ends combat upstream
     * (aicombat.cpp:202-203 @ f4bec41); Java keeps chasing with
     * attacks gated off, unchanged here.
     */
    static boolean forcedFleeEntry(boolean canFight, boolean actorHitAttemptOnPlayer,
                                   boolean playerStruckMe) {
        return !canFight && FleeRules.forcedFlee(true, actorHitAttemptOnPlayer, playerStruckMe);
    }

    /**
     * OpenMW aicombat.cpp:363-467 @ f4bec41 updateFleeing. Decisions
     * live in FleeRules; movement rides armWalkTo/stepPath. On a
     * re-pick the Idle gate (idleTriggersRun) rolls a connected
     * pathgrid node as the destination (fleePathgridNode) and holds
     * that run until arrival; with no trigger, graph, or candidate
     * it falls back to the 1s blind run. Entry runs on
     * reaction ticks with the prepareNextAction flee decision
     * (aicombataction.cpp:242 @ f4bec41) inside flee distance, and
     * takes the ActionFlee 3s cooldown (aicombataction.hpp:30
     * @ f4bec41) so the next action pick waits; the enemy is the
     * player NPC, never a werewolf in Java state. Forced entry
     * (forcedFleeEntry) bypasses the rating decision and the flee
     * setting; its episode ends when the actor can fight again, and
     * the healed-past-flee-percent exit does not apply while forced.
     * Otherwise fleeing ends past flee distance out of sight, or
     * healed past the AIDT flee percent. The decidesFlee summons
     * argument stays false: Java has no summoned-creature map yet
     * (aicombataction.cpp:549-551 @ f4bec41 branch unreachable).
     * Returns true while the flee step owned this frame.
     */
    private boolean updateFleeing(NpcActor actor, float dt, float scale, float boundsDist,
                                  boolean reactionElapsed) {
        int fleeSetting = actor.creature
            ? io.github.jvmmw.actor.DetectionRules.effectiveCreatureFlee(
                actor.creaRecord.aiFlee, actor.creaRecord.hasAidData)
            : (actor.npcRecord == null ? 0 : actor.npcRecord.aiFlee);
        float healthPct = actor.vitals.maxHealth() > 0f
            ? actor.vitals.health / actor.vitals.maxHealth() * 100f : 100f;
        float dx = playerX - actor.tesPos[0];
        float dy = playerY - actor.tesPos[1];
        float dist = (float) Math.hypot(dx, dy);
        float dzToPlayer = playerZ - actor.tesPos[2];
        float centerDist = (float) Math.sqrt(dx * dx + dy * dy + dzToPlayer * dzToPlayer);
        if (!actor.fleeing) {
            if (!reactionElapsed) {
                return false;
            }
            // Forced entry first (aicombat.cpp:188-225 @ f4bec41):
            // ActionFlee replaces the decision outright, so a zero
            // flee setting or a losing rating cannot block it.
            boolean forced = forcedFleeEntry(
                canFightNow(actor, boundsDist, centerDist, Math.abs(dzToPlayer)),
                actor.hitAttemptOnPlayer, actor.playerStruckMe);
            if (!forced) {
                if (fleeSetting <= 0) {
                    return false;
                }
                float aggroDist = actorCanMoveByZ(actor) ? dist : centerDist;
                float fleeRating = FleeRules.fleeRating(fleeSetting,
                    healthPct / 100f, actor.creature ? actor.creaRecord.level : actor.npcRecord.level,
                    !actor.creature, true, playerWerewolf,
                    CombatRules.fightDistanceBias(aggroDist));
                if (!FleeRules.withinStartDistance(boundsDist)
                    || !FleeRules.decidesFlee(fleeRating, antiFleeRating(actor), false)) {
                    return false;
                }
            }
            stopAttack(actor);
            actor.fleeing = true;
            actor.fleeForced = forced;
            actor.fleeTimer = 0f;
            actor.fleeToPathgrid = false;
            actor.actionCooldownLeft = Math.max(actor.actionCooldownLeft,
                FleeRules.ACTION_FLEE_COOLDOWN_SECONDS);
        } else if (actor.fleeForced
            && canFightNow(actor, boundsDist, centerDist, Math.abs(dzToPlayer))) {
            // Can fight again: the forced episode ends and the normal
            // flee exits resume (aicombat.cpp:230-240 @ f4bec41 subset).
            actor.fleeForced = false;
        }
        boolean blocked = losBlockedNow(actor, actor.tesPos[2] + 64f * actor.sz);
        boolean stopNow = actor.fleeForced
            ? (dist > FleeRules.FLEE_DISTANCE && blocked)
            : FleeRules.shouldStopFleeing(dist, blocked, healthPct, fleeSetting);
        if (stopNow) {
            actor.fleeing = false;
            actor.fleeForced = false;
            actor.fleeToPathgrid = false;
            return false;
        }
        actor.fleeTimer += dt;
        // Idle re-pick (aicombat.cpp:376-446 @ f4bec41): a destination
        // run holds until arrival, a blind run re-picks every second.
        boolean repick = actor.fleeToPathgrid
            ? !actor.walking
            : FleeRules.blindRunExpired(actor.fleeTimer) || !actor.walking;
        if (repick) {
            actor.fleeTimer = 0f;
            actor.fleeToPathgrid = false;
            float triggerDist = playerUsesRanged() ? 1000f
                : (float) (playerAvatar != null ? actorReach(playerAvatar) : actorReach(actor));
            int node = FleeRules.idleTriggersRun(!blocked, boundsDist, triggerDist)
                ? fleePathgridNode(actor) : -1;
            if (node >= 0) {
                actor.fleeToPathgrid = true;
                PathgridGraph graph = actor.graph;
                armWalkTo(actor, graph.wx[node], graph.wy[node], graph.wz[node]);
            } else {
                float[] dest = FleeRules.blindDestination(actor.tesPos[0], actor.tesPos[1], dx, dy);
                armWalkTo(actor, dest[0], dest[1], actor.tesPos[2]);
            }
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
        turnToward(actor, (float) Math.atan2(-dx, -dy), dt, TURN_EPS_MELEE);
        return true;
    }

    /**
     * Idle destination pick (aicombat.cpp:382-417 @ f4bec41): a
     * random point from the closest node's component, the closest
     * excluded. Pure-water creatures never take the branch
     * upstream; a missing graph is fetched for the actor's tile
     * and cached on the actor. -1 leaves the caller on the blind
     * run.
     */
    private int fleePathgridNode(NpcActor actor) {
        if (actor.water || (actor.creature && actor.creaRecord != null && actor.creaRecord.pureWater())) {
            return -1;
        }
        PathgridGraph graph = actor.graph;
        if (!graph.usable()) {
            graph = graphFor(currentCell, actor.tesPos);
            actor.graph = graph;
        }
        if (!graph.usable()) {
            return -1;
        }
        return FleeRules.fleeDestinationIndex(graph.wx, graph.wy, graph.wz, graph.component,
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], combatRng::nextInt);
    }

    /** OpenMW aicombat.cpp:581-590 @ f4bec41 backing-up gate. Java skips the obstacle and cliff raycasts, and the actor's own reach stands in for the target weapon range. */
    private boolean shouldBackUp(NpcActor actor, float boundsDist) {
        if (playerUsesRanged()) {
            return false;
        }
        return boundsDist <= actorReach(actor) * 1.5f;
    }

    private boolean playerUsesRanged() {
        EsmObject weapon = playerAvatar == null ? null : playerAvatar.weaponObj;
        return weapon != null && (CombatRules.isRangedWeaponType(weapon.weaponType)
            || CombatRules.isThrownWeaponType(weapon.weaponType));
    }

    private void backUpStep(NpcActor actor, float dt, float scale, float dx, float dy) {
        float len = Math.max(1e-4f, (float) Math.hypot(dx, dy));
        if (!actor.walking) {
            armWalkTo(actor, actor.tesPos[0] - dx / len * 128f, actor.tesPos[1] - dy / len * 128f,
                actor.tesPos[2]);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
        turnToward(actor, (float) Math.atan2(dx, dy), dt);
    }

    /** OpenMW aicombat.cpp:697-704 @ f4bec41 (stopAttack): only the combat-move strafe clears. */
    private static void stopAttack(NpcActor actor) {
        actor.combatMoveStrafe = 0f;
        clearPendingSwing(actor);
    }

    private int itemCount(NpcActor actor, String itemIdLower) {
        // OpenMW containerstore.cpp:286-293 @ f4bec41 (count): absolute
        // counts summed over the actor store. Unseeded actors fall
        // back to the template counts.
        if (actor.storeSeeded && actor.store != null) {
            return Math.max(0, actor.store.count(itemIdLower));
        }
        if (actor.npcRecord == null) {
            return 0;
        }
        Integer count = actor.npcRecord.inventoryCounts.get(itemIdLower);
        return count == null ? 0 : Math.max(0, count);
    }

    private boolean isEquippedItem(NpcActor actor, EsmObject item) {
        if (actor.weaponObj == item || actor.rangedWeaponObj == item) {
            return true;
        }
        if (actor.armorBySlot != null) {
            for (ItemUnit worn : actor.armorBySlot.values()) {
                if (worn != null && worn.obj == item) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasOneHandedWeaponItem(NpcActor actor) {
        for (EsmObject item : actor.inventoryItems) {
            if ("WEAP".equals(item.rec)
                && (item.weaponType == 0 || item.weaponType == 1 || item.weaponType == 3
                    || item.weaponType == 7)) {
                return true;
            }
        }
        return false;
    }

    private int enchantingSkill(NpcActor actor) {
        return actor.creature ? 0 : (int) actor.stats.modifiedSkill(io.github.jvmmw.actor.PlayerStats.SKILL_ENCHANT);
    }

    private java.util.function.Function<String, Integer> spellTypeFn() {
        return id -> {
            if (id == null || currentCell == null) {
                return null;
            }
            EsmSpell spell = currentCell.spells.get(id.toLowerCase(Locale.ROOT));
            if (spell == null) {
                spell = currentCell.spells.get(id);
            }
            return spell == null ? null : spell.type;
        };
    }

    private java.util.List<EsmSpell> knownSpellsOf(NpcActor actor) {
        java.util.List<EsmSpell> known = new ArrayList<>();
        if (currentCell == null) {
            return known;
        }
        java.util.List<String> ids = null;
        if (actor.creature) {
            if (actor.creaRecord != null) {
                ids = actor.creaRecord.spells;
            }
        } else if (actor.spells != null) {
            ids = actor.spells.getSpells();
        }
        if (ids != null) {
            for (String id : ids) {
                EsmSpell spell = currentCell.spells.get(id.toLowerCase(Locale.ROOT));
                if (spell != null) {
                    known.add(spell);
                }
            }
        }
        return known;
    }

    private int[] skillArrayOf(NpcActor actor) {
        int[] skills = new int[27];
        for (int i = 0; i < skills.length; i++) {
            skills[i] = (int) actor.stats.modifiedSkill(i);
        }
        return skills;
    }

    private boolean isRacePower(NpcActor actor, String spellId) {
        if (actor.creature || actor.npcRecord == null || currentCell == null || spellId == null) {
            return false;
        }
        EsmRace race = currentCell.races.get(actor.npcRecord.race.toLowerCase(Locale.ROOT));
        return race != null && race.powers.contains(spellId.toLowerCase(Locale.ROOT));
    }

    /**
     * Rating state for one actor against the player (or with no
     * enemy for potions), per spellpriority.cpp @ f4bec41 inputs.
     * Awareness, swim locomotion, and summoned tracking have no
     * Java state yet and read neutral.
     */
    private MagicRules.RateState rateStateFor(NpcActor actor, boolean enemyPresent,
                                              float boundLongbowAmmoRating) {
        MagicRules.RateState s = new MagicRules.RateState();
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        s.actorIsNpc = !actor.creature;
        s.actorHasInventory = true;
        if (!actor.creature && actor.npcRecord != null) {
            EsmRace race = currentCell.races.get(actor.npcRecord.race.toLowerCase(Locale.ROOT));
            s.actorRaceBeast = race != null && race.beast();
        }
        s.actorHasOneHandedWeapon = hasOneHandedWeaponItem(actor);
        s.actorEncumbrance = actorEncumbranceWeight(actor);
        s.actorCapacity = MovementRules.capacity(movementGmsts, (int) actor.stats.modifiedAttribute(0));
        s.healthCurrent = actor.vitals.health;
        s.healthModified = actor.vitals.maxHealth();
        s.magickaCurrent = actor.vitals.magicka;
        s.magickaModified = actor.vitals.maxMagicka();
        s.fatigueCurrent = actor.vitals.fatigue;
        s.fatigueModified = actor.vitals.maxFatigue();
        s.restoreMagickaPriority = MagicRules.getRestoreMagickaPriority(knownSpellsOf(actor), mgefs,
            s.magickaCurrent, s.magickaModified);
        s.actorHasSummoned = false;
        s.actorUnderwater = false;
        s.actorSkills = skillArrayOf(actor);
        s.actorEffects = actor.effects;
        s.actorRef = actorRef(actor);
        s.enemyPresent = enemyPresent;
        s.enemyIsNpc = true;
        s.enemyHasInventory = true;
        s.enemyParalyzed = effectAggregate(playerEffects, MagicRules.EFFECT_PARALYZE) > 0;
        s.enemyKnockedDown = playerEffectStats != null && playerEffectStats.getKnockedDown();
        s.enemyDrawState = playerDrawState;
        s.enemySilenceMagnitude = effectAggregate(playerEffects, MagicRules.EFFECT_SILENCE);
        s.enemyMagickaCurrent = playerMagickaCurrent;
        s.enemyEncumbrance = playerEncumbrance;
        s.enemyCapacity = playerCapacity;
        s.enemyUnderwater = playerSwimming;
        s.enemyHasArmor = playerHasArmor;
        s.enemyHasWeapon = playerHasWeapon;
        s.enemySkills = playerSkills;
        s.enemyAttributes = playerAttributes;
        s.enemyEffects = playerEffects;
        java.util.function.Function<String, Integer> typeFn = spellTypeFn();
        s.selfDispelPositive = MagicRules.numEffectsToDispel(actor.effects, mgefs, typeFn, -1, false);
        s.selfDispelNegative = MagicRules.numEffectsToDispel(actor.effects, mgefs, typeFn, -1, true);
        s.enemyDispelPositive = MagicRules.numEffectsToDispel(playerEffects, mgefs, typeFn, -1, false);
        s.enemyDispelNegative = MagicRules.numEffectsToDispel(playerEffects, mgefs, typeFn, -1, true);
        s.selfParalyzeCount = MagicRules.numEffectsToDispel(actor.effects, mgefs, typeFn,
            MagicRules.EFFECT_PARALYZE, false);
        s.selfPoisonCount = MagicRules.numEffectsToDispel(actor.effects, mgefs, typeFn,
            MagicRules.EFFECT_POISON, false);
        s.boundLongbowAmmoRating = boundLongbowAmmoRating;
        return s;
    }

    private float playerMaxAttackDistance() {
        EsmObject weapon = null;
        boolean ranged = false;
        float ammoSpeed = 1f;
        if (playerAvatar != null) {
            if (playerAvatar.rangedWeaponObj != null) {
                weapon = playerAvatar.rangedWeaponObj;
                ranged = true;
                if (playerAvatar.ammoObj != null) {
                    ammoSpeed = playerAvatar.ammoObj.weaponSpeed;
                }
            } else {
                weapon = playerAvatar.weaponObj;
            }
        }
        float reach = weapon != null ? weapon.weaponReach : -1f;
        return CombatRules.maxAttackDistance(reach, ranged, ammoSpeed, false, 0f, false, false);
    }

    private CombatRules.WeaponRatingContext weaponCtxFor(NpcActor actor, float boundsDist) {
        CombatRules.WeaponRatingContext ctx = new CombatRules.WeaponRatingContext();
        ctx.attacker = attackerFighter(actor);
        ctx.defender = playerFighter;
        ctx.defenderUnaware = false;
        ctx.strength = ctx.attacker.strength;
        ctx.actorIsNpc = !actor.creature;
        ctx.creatureCombat = actor.creaRecord != null ? actor.creaRecord.combat : 0;
        ctx.actorUnderwater = false;
        ctx.enemyUnderwater = playerSwimming;
        ctx.distMinusHalfExtents = boundsDist;
        ctx.enemyMaxAttackDistance = playerMaxAttackDistance();
        ctx.enemyWerewolf = playerWerewolf;
        ctx.enemyResistNormalPercent = effectAggregate(playerEffects,
            MagicRules.EFFECT_RESIST_NORMAL_WEAPONS);
        ctx.enemyWeakNormalPercent = effectAggregate(playerEffects,
            MagicRules.EFFECT_WEAKNESS_TO_NORMAL_WEAPONS);
        return ctx;
    }

    private CombatRules.WeaponRatingInput ratingInputFor(NpcActor actor, EsmObject item,
                                                         EsmMagicEffect[] mgefs, MagicRules.RateState s) {
        CombatRules.WeaponRatingInput in = new CombatRules.WeaponRatingInput();
        in.weapon = item;
        ItemUnit unit = unitFor(actor, item);
        ItemInstance inst = unit == null ? instanceFor(actor, item) : null;
        in.itemHealth = unit != null ? unitHealthCurrent(item, unit)
            : CombatRules.itemHealthCurrent(item, inst);
        in.normalizedHealth = unit != null ? unitHealthNormalized(item, unit)
            : CombatRules.itemHealthNormalized(item, inst);
        int usage = CombatRules.usageSkillFor(item.weaponType);
        in.equipmentSkill = actor.creature
            ? (actor.creaRecord != null ? actor.creaRecord.combat : 0)
            : (int) actor.stats.modifiedSkill(usage);
        if (item.enchantId != null && !item.enchantId.isEmpty() && currentCell != null) {
            EsmEnchantment en = currentCell.enchants.get(item.enchantId.toLowerCase(Locale.ROOT));
            if (en != null && en.type == EsmEnchantment.WHEN_STRIKES) {
                in.enchantWhenStrikes = true;
                in.enchantCharge = (int) (unit != null
                    ? unit.getEnchantmentCharge() : MagicRules.rawEnchantCharge(inst));
                in.enchantCastCost = MagicRules.effectiveEnchantmentCastCost(en, mgefs,
                    enchantingSkill(actor));
                in.enchantRating = MagicRules.rateEffects(en.effects, mgefs, s, false);
            }
        }
        return in;
    }

    /**
     * OpenMW aicombataction.cpp:162-249 @ f4bec41 (prepareNextAction):
     * potions and enchanted items first, then weapons, then spells,
     * each strictly beating the running best rating. The flee
     * decision itself stays in updateFleeing against this choice's
     * anti-flee rating. Creatures rate weapons only; Java creatures
     * never cast or drink. Potion wins drink at selection, as in
     * OpenMW; enchanted-item execution happens in the cast branch.
     * Ratings read the exact store entry's condition and charge.
     */
    private void selectCombatAction(NpcActor actor, float boundsDist) {
        actor.selectedActionKind = CombatRules.ACTION_WEAPON;
        actor.selectedWeaponObj = null;
        actor.selectedWeaponUnit = null;
        actor.selectedAmmoObj = null;
        actor.selectedSpellId = "";
        actor.selectedItemId = "";
        actor.selectedAntiFleeRating = 0f;
        actor.actionCooldownLeft = 0f;
        // OpenMW aicombataction.cpp:170-174 @ f4bec41: a werewolf actor
        // keeps the default hand-to-hand action and rates nothing else.
        if (!actor.creature && actor.stats.isWerewolf()) {
            return;
        }
        if (currentCell == null || playerFighter == null) {
            return;
        }
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        CombatRules.WeaponRatingContext wctx = weaponCtxFor(actor, boundsDist);
        java.util.List<CombatRules.WeaponRatingInput> weaponInputs = new ArrayList<>();
        MagicRules.RateState scratchState = rateStateFor(actor, true, 0f);
        for (EsmObject item : actor.inventoryItems) {
            if ("WEAP".equals(item.rec) && itemCount(actor, item.id.toLowerCase(Locale.ROOT)) > 0) {
                weaponInputs.add(ratingInputFor(actor, item, mgefs, scratchState));
            }
        }
        for (CombatRules.WeaponRatingInput in : weaponInputs) {
            if (CombatRules.weaponClassFor(in.weapon.weaponType) == CombatRules.WEAPON_CLASS_AMMO) {
                wctx.attacker = ratingAttacker(actor, in);
                break;
            }
        }
        CombatRules.AmmoPick arrowPick = CombatRules.rateAmmoPick(weaponInputs, 12, wctx);
        CombatRules.AmmoPick boltPick = CombatRules.rateAmmoPick(weaponInputs, 13, wctx);
        MagicRules.RateState s = rateStateFor(actor, true, arrowPick.rating);
        // Rebuild weapon enchant terms against the final rating state.
        weaponInputs.clear();
        for (EsmObject item : actor.inventoryItems) {
            if ("WEAP".equals(item.rec) && itemCount(actor, item.id.toLowerCase(Locale.ROOT)) > 0) {
                weaponInputs.add(ratingInputFor(actor, item, mgefs, s));
            }
        }
        float bestRating = 0f;
        if (!actor.creature) {
            MagicRules.RateState potionState = rateStateFor(actor, false, arrowPick.rating);
            for (EsmObject item : actor.inventoryItems) {
                if (itemCount(actor, item.id.toLowerCase(Locale.ROOT)) <= 0) {
                    continue;
                }
                if (UseRules.isPotion(item)) {
                    float rating = MagicRules.ratePotion(item.effects, mgefs, potionState);
                    if (rating > bestRating) {
                        bestRating = rating;
                        actor.selectedActionKind = CombatRules.ACTION_POTION;
                        actor.selectedItemId = item.id;
                        actor.selectedAntiFleeRating = Float.MAX_VALUE;
                    }
                } else if (item.enchantId != null && !item.enchantId.isEmpty()) {
                    EsmEnchantment en = currentCell.enchants.get(item.enchantId.toLowerCase(Locale.ROOT));
                    if (en == null) {
                        continue;
                    }
                    ItemUnit chargeUnit = unitFor(actor, item);
                    int charge = (int) (chargeUnit != null ? chargeUnit.getEnchantmentCharge()
                        : MagicRules.rawEnchantCharge(instanceFor(actor, item)));
                    int castCost = MagicRules.effectiveEnchantmentCastCost(en, mgefs,
                        enchantingSkill(actor));
                    float rating = MagicRules.rateMagicItem(en, mgefs, charge, castCost,
                        isEquippedItem(actor, item), s, item.id);
                    if (rating > bestRating) {
                        bestRating = rating;
                        actor.selectedActionKind = CombatRules.ACTION_ENCHANTED_ITEM;
                        actor.selectedItemId = item.id;
                        actor.selectedAntiFleeRating = Float.MAX_VALUE;
                    }
                }
            }
        }
        for (CombatRules.WeaponRatingInput in : weaponInputs) {
            if (CombatRules.weaponClassFor(in.weapon.weaponType) == CombatRules.WEAPON_CLASS_AMMO) {
                continue;
            }
            wctx.attacker = ratingAttacker(actor, in);
            float rating = CombatRules.rateWeapon(wctx, in, -1, arrowPick.rating, boltPick.rating);
            if (rating > bestRating) {
                bestRating = rating;
                actor.selectedActionKind = CombatRules.ACTION_WEAPON;
                actor.selectedWeaponObj = in.weapon;
                actor.selectedWeaponUnit = unitFor(actor, in.weapon);
                actor.selectedItemId = in.weapon.id;
                actor.selectedAmmoObj = CombatRules.ammoTypeFor(in.weapon.weaponType) == 12
                    ? arrowPick.weapon
                    : CombatRules.ammoTypeFor(in.weapon.weaponType) == 13 ? boltPick.weapon : null;
                actor.selectedAntiFleeRating = rateWeaponForFlee(actor, in.weapon, actor.selectedAmmoObj);
                actor.selectedSpellId = "";
            }
        }
        if (actor.spells != null && !actor.spells.isEmpty()) {
            fillSchoolScratch(actor);
            double willpower = npcWillpower(actor);
            double luck = npcLuck(actor);
            double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
            double sound = effectAggregate(actor.effects, MagicRules.EFFECT_SOUND);
            double silence = effectAggregate(actor.effects, MagicRules.EFFECT_SILENCE);
            for (String spellId : actor.spells.getSpells()) {
                EsmSpell spell = currentCell.spells.get(spellId.toLowerCase(Locale.ROOT));
                if (spell == null) {
                    continue;
                }
                boolean powerReady = spell.type != EsmSpell.TYPE_POWER
                    || actor.spells.canUsePower(spell.id, hoursPassedNow);
                double uncapped = MagicRules.uncappedCastChance(spell, mgefs, schoolScratch, willpower,
                    luck, fatigueTerm, sound, silence, actor.vitals.magicka, true, powerReady);
                double chance = Math.max(0.0, Math.min(100.0, uncapped));
                float rating = MagicRules.rateSpell(spell, mgefs, chance, s, isRacePower(actor, spell.id));
                if (rating > bestRating) {
                    bestRating = rating;
                    actor.selectedActionKind = CombatRules.ACTION_SPELL;
                    actor.selectedSpellId = spell.id;
                    actor.selectedAntiFleeRating = CombatRules.vanillaRateSpell(
                        hasTargetLine(spell), chance, playerSwimming);
                    actor.selectedWeaponObj = null;
                    actor.selectedWeaponUnit = null;
                    actor.selectedAmmoObj = null;
                    actor.selectedItemId = "";
                }
            }
        }
        if (actor.selectedActionKind == CombatRules.ACTION_POTION
            || actor.selectedActionKind == CombatRules.ACTION_ENCHANTED_ITEM) {
            actor.actionCooldownLeft = 0.75f;
        }
        if (actor.selectedActionKind == CombatRules.ACTION_WEAPON) {
            actor.drawState = actor.selectedWeaponObj != null
                ? CombatRules.DRAW_WEAPON : CombatRules.DRAW_NONE;
            equipSelectedWeapon(actor);
        } else if (actor.selectedActionKind == CombatRules.ACTION_SPELL
            || actor.selectedActionKind == CombatRules.ACTION_ENCHANTED_ITEM) {
            actor.drawState = CombatRules.DRAW_SPELL;
        }
        if (actor.selectedActionKind == CombatRules.ACTION_SPELL && actor.spells != null) {
            actor.spells.setSelectedSpell(actor.selectedSpellId);
        }
        if (actor.selectedActionKind == CombatRules.ACTION_POTION) {
            EsmObject potion = currentCell.objects.get(actor.selectedItemId.toLowerCase(Locale.ROOT));
            if (potion != null) {
                drinkPotion(actor, potion);
            }
        }
    }

    /** Attacker snapshot with the candidate weapon's skill, weight, and flags for hit chance. */
    private CombatRules.Fighter ratingAttacker(NpcActor actor, CombatRules.WeaponRatingInput in) {
        CombatRules.Fighter att = attackerFighter(actor);
        att.skill = actor.creature
            ? (actor.creaRecord != null ? actor.creaRecord.combat : 0)
            : in.equipmentSkill;
        att.weaponWeight = in.weapon != null ? in.weapon.weight : 0;
        att.weaponFlags = in.weapon != null ? in.weapon.weaponFlags : 0;
        att.weaponEnchanted = in.weapon != null && in.weapon.enchantId != null
            && !in.weapon.enchantId.isEmpty();
        att.hasWeapon = in.weapon != null;
        return att;
    }

    /**
     * Repoint the held gear fields at the selected weapon. A thrown
     * weapon rides the ranged fields as its own projectile and
     * ammunition (weaponanimation.cpp:137-143 @ f4bec41), so the bow
     * fire path throws it and spends one stack unit per throw.
     */
    private void equipSelectedWeapon(NpcActor actor) {
        EsmObject weapon = actor.selectedWeaponObj;
        ItemUnit weaponUnit = actor.selectedWeaponUnit;
        actor.weaponObj = null;
        actor.weaponUnit = null;
        actor.rangedWeaponObj = null;
        actor.rangedWeaponUnit = null;
        actor.ammoObj = null;
        actor.ammoLeft = 0;
        actor.ammoItemId = "";
        if (weapon == null) {
            syncActorWornUnits(actor);
            return;
        }
        int weaponClass = CombatRules.weaponClassFor(weapon.weaponType);
        if (weaponClass == CombatRules.WEAPON_CLASS_RANGED
                || weaponClass == CombatRules.WEAPON_CLASS_THROWN) {
            actor.rangedWeaponObj = weapon;
            actor.rangedWeaponUnit = weaponUnit;
            if (weaponClass == CombatRules.WEAPON_CLASS_THROWN) {
                // weaponanimation.cpp:137-143 @ f4bec41: the thrown
                // weapon is both projectile and ammunition; one unit
                // leaves the stack per throw (fireRanged consumes
                // ammoItemId, which names the weapon record here).
                actor.ammoObj = weapon;
                actor.ammoItemId = weapon.id.toLowerCase(Locale.ROOT);
                actor.ammoLeft = itemCount(actor, actor.ammoItemId);
            } else {
                actor.ammoObj = actor.selectedAmmoObj;
                if (actor.selectedAmmoObj != null) {
                    actor.ammoItemId = actor.selectedAmmoObj.id.toLowerCase(Locale.ROOT);
                    actor.ammoLeft = itemCount(actor, actor.ammoItemId);
                }
            }
        } else {
            actor.weaponObj = weapon;
            actor.weaponUnit = weaponUnit;
        }
        syncActorWornUnits(actor);
    }

    /**
     * Spend one stack unit from an actor's store (drinkPotion and
     * CastOnce consumption; containerstore.cpp:675-707 @ f4bec41
     * remove by entry). Unseeded actors fall back to the template
     * counts, as before.
     */
    private static void consumeLootUnit(NpcActor actor, String itemId) {
        if (actor == null || itemId == null) {
            return;
        }
        String key = itemId.toLowerCase(Locale.ROOT);
        if (actor.storeSeeded && actor.store != null) {
            ItemUnit unit = actor.store.search(key);
            if (unit != null) {
                actor.store.remove(unit, 1);
            }
            return;
        }
        if (actor.npcRecord != null) {
            Map<String, Integer> counts = actor.npcRecord.inventoryCounts;
            Integer count = counts.get(key);
            if (count != null) {
                if (count <= 1) {
                    counts.remove(key);
                } else {
                    counts.put(key, count - 1);
                }
            }
        }
    }

    /** Drink one potion: spend the stack unit and land its effects on the actor. */
    private void drinkPotion(NpcActor actor, EsmObject potion) {
        consumeLootUnit(actor, potion.id);
        CombatRules.Fighter att = snapshot(actor);
        MagicRules.Caster caster = new MagicRules.Caster(att.willpower, att.luck,
            CombatRules.fatigueTerm(att.fatigueCurrent, att.fatigueMax), 100.0);
        applyFiltered(actor.effects, potion.effects, -1, currentCell.magicEffectsByIndex, potion.id,
            caster, actorTarget(actor), null, null, -1, false, actorRef(actor), potion.id, true);
    }

    /** First target-range effect speed for maxAttackDistance, or 0 (aicombataction.cpp:356-392 @ f4bec41). */
    private float targetEffectSpeedOf(java.util.List<EsmEffect> lines) {
        if (lines != null && currentCell != null) {
            for (EsmEffect line : lines) {
                if (line.range == MagicRules.EFFECT_RANGE_TARGET && line.effectId >= 0
                    && line.effectId < currentCell.magicEffectsByIndex.length) {
                    EsmMagicEffect mgef = currentCell.magicEffectsByIndex[line.effectId];
                    if (mgef != null) {
                        return mgef.speed;
                    }
                }
            }
        }
        return 0f;
    }

    /**
     * Enchanted item cast (aicombataction.cpp:38-59 @ f4bec41 draw
     * path): self lines land on the actor, the rest fly as a bolt.
     * No magicka is paid and charge is not spent yet.
     */
    /**
     * OpenMW spellcasting.cpp:276-368 @ f4bec41 (CastSpell::cast
     * item): no cast roll for items. WhenUsed pays charge through
     * the gate before any line lands; CastOnce consumes one unit.
     * An insufficient charge refuses silently for NPCs.
     */
    private void fireEnchantCast(NpcActor actor, EsmEnchantment enchantment, String itemId) {
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        EsmObject itemObj = itemId == null ? null
            : currentCell.objects.get(itemId.toLowerCase(Locale.ROOT));
        int castCost = MagicRules.effectiveEnchantmentCastCost(enchantment, mgefs, enchantingSkill(actor));
        ItemUnit chargeUnit = unitFor(actor, itemObj);
        boolean paid = chargeUnit != null
            ? spendUnitEnchantmentCharge(chargeUnit, enchantment, mgefs, castCost, false)
            : MagicRules.spendEnchantmentCharge(instanceFor(actor, itemObj), enchantment, mgefs,
                castCost, false, false);
        if (!paid) {
            return;
        }
        if (enchantment.type == EsmEnchantment.CAST_ONCE) {
            consumeLootUnit(actor, itemId);
        }
        double willpower = npcWillpower(actor);
        double luck = npcLuck(actor);
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        EsmSpell spell = new EsmSpell();
        spell.id = itemId;
        spell.type = EsmSpell.TYPE_SPELL;
        spell.effects.addAll(enchantment.effects);
        playCastAnim(actor, firstRangeName(spell));
        float castFx = (float) Math.sin(actor.yaw);
        float castFz = -(float) Math.cos(actor.yaw);
        float fx = actor.tesPos[0] + castFx * 48f;
        float fy = actor.tesPos[2] + 64f * actor.sz;
        float fz = -actor.tesPos[1] + castFz * 48f;
        queueFlash(fx, fy, fz, ProjectilePool.spellElement(spell));
        MagicRules.Caster caster = new MagicRules.Caster(willpower, luck, fatigueTerm, 100.0);
        applyFiltered(actor.effects, enchantment.effects, 0, mgefs, itemId, caster,
            actorTarget(actor), null, null, -1, false, actorRef(actor), itemId, false);
        int types = MagicRules.getRangeTypes(enchantment.effects);
        if ((types & (MagicRules.RANGE_TOUCH | MagicRules.RANGE_TARGET)) == 0) {
            return;
        }
        float sx = actor.tesPos[0];
        float sy = actor.tesPos[2] + 64f * actor.sz;
        float sz = -actor.tesPos[1];
        combatTargetChestGl(actor, aimGlScratch);
        float dx = aimGlScratch[0] - sx;
        float dy = aimGlScratch[1] - sy;
        float dz = aimGlScratch[2] - sz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            return;
        }
        float speed = (float) MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED,
            MagicRules.averageMgefSpeed(spell.effects, mgefs));
        CombatRules.aimDirToMovingTarget(dx, dy, dz,
            actor.lastAimX, actor.lastAimY, actor.lastAimZ,
            aimGlScratch[0], aimGlScratch[1], aimGlScratch[2],
            CombatRules.AI_REACTION_TIME, (float) MagicRules.TARGET_SPELL_MAX_SPEED, aimOut);
        actor.lastAimX = aimGlScratch[0];
        actor.lastAimY = aimGlScratch[1];
        actor.lastAimZ = aimGlScratch[2];
        float alen = (float) Math.sqrt(aimOut[0] * aimOut[0] + aimOut[1] * aimOut[1] + aimOut[2] * aimOut[2]);
        if (alen < 1e-6f) {
            return;
        }
        float ux = aimOut[0] / alen;
        float uy = aimOut[1] / alen;
        float uz = aimOut[2] / alen;
        queueBoltShot(actor, sx + ux * 48f, sy + uy * 48f, sz + uz * 48f,
            ux * speed, uy * speed, uz * speed, spell, mgefs,
            (float) willpower, (float) luck, (float) fatigueTerm, 0f);
    }

    /**
     * OpenMW aicombataction.cpp:428-505 @ f4bec41 (canFight) with
     * injected world answers. Hidden targets need a fresh
     * awareness roll; water mediums come from WaterRules against
     * the player cell level; water walking reads the effect plus
     * feet in the water (no Bullet water standing test exists);
     * terrain height comes from the Bullet floor ray.
     */
    private boolean canFightNow(NpcActor actor, float boundsDist, float centerDist, float absDz) {
        float maxAtk;
        boolean spellDraw = false;
        float targetSpeed = 0f;
        EsmObject weapon = null;
        boolean ranged = false;
        float ammoSpeed = 1f;
        boolean hasSpellAndEnchant = false;
        if (currentCell != null && actor.selectedActionKind == CombatRules.ACTION_SPELL) {
            EsmSpell spell = currentCell.spells.get(actor.selectedSpellId.toLowerCase(Locale.ROOT));
            if (spell != null) {
                spellDraw = true;
                targetSpeed = targetEffectSpeedOf(spell.effects);
            }
            for (EsmObject item : actor.inventoryItems) {
                if (item.enchantId != null && !item.enchantId.isEmpty()
                    && itemCount(actor, item.id.toLowerCase(Locale.ROOT)) > 0) {
                    hasSpellAndEnchant = true;
                    break;
                }
            }
        } else if (currentCell != null
            && actor.selectedActionKind == CombatRules.ACTION_ENCHANTED_ITEM) {
            EsmObject item = currentCell.objects.get(actor.selectedItemId.toLowerCase(Locale.ROOT));
            EsmEnchantment en = item != null && item.enchantId != null && !item.enchantId.isEmpty()
                ? currentCell.enchants.get(item.enchantId.toLowerCase(Locale.ROOT)) : null;
            if (en != null) {
                spellDraw = true;
                targetSpeed = targetEffectSpeedOf(en.effects);
            }
        } else if (actor.selectedActionKind == CombatRules.ACTION_WEAPON) {
            weapon = actor.selectedWeaponObj;
            if (weapon != null) {
                // aicombataction.cpp:397-405 @ f4bec41: every non-melee
                // weapon, thrown included, takes the projectile band;
                // the ammo speed term needs an ammo-slot item, which
                // a thrown stack never has.
                int selectedClass = CombatRules.weaponClassFor(weapon.weaponType);
                if (selectedClass == CombatRules.WEAPON_CLASS_RANGED
                        || selectedClass == CombatRules.WEAPON_CLASS_THROWN) {
                    ranged = true;
                    if (selectedClass == CombatRules.WEAPON_CLASS_RANGED
                            && actor.selectedAmmoObj != null) {
                        ammoSpeed = actor.selectedAmmoObj.weaponSpeed;
                    }
                }
            }
        }
        float reach = weapon != null ? weapon.weaponReach : -1f;
        maxAtk = CombatRules.maxAttackDistance(reach, ranged, ammoSpeed, spellDraw, targetSpeed,
            hasSpellAndEnchant, false);
        float chestZ = actor.tesPos[2] + 64f * actor.sz;
        boolean losClear = !losBlockedNow(actor, chestZ, actor.combatTarget);
        boolean hidden = effectAggregate(playerEffects, MagicRules.EFFECT_INVISIBILITY) > 0
            || effectAggregate(playerEffects, MagicRules.EFFECT_CHAMELEON) >= 75;
        boolean pureWater = actor.creature && actor.creaRecord != null && actor.creaRecord.pureWater();
        boolean pureLand = actor.creature && actor.creaRecord != null && actor.creaRecord.pureLand();
        boolean pureFly = actor.creature && actor.creaRecord != null && actor.creaRecord.pureFlying();
        boolean bipedal = actor.creature
            ? (actor.creaRecord != null && actor.creaRecord.bipedal()) : true;
        boolean canWalk = actor.creature
            ? (actor.creaRecord != null && actor.creaRecord.canWalkFlag()) : true;
        boolean canFly = actor.creature && actor.creaRecord != null && actor.creaRecord.flies();
        float terrain = BulletWorld.floorY(playerX, playerZ, -playerY);
        if (Float.isNaN(terrain)) {
            terrain = 0f;
        }
        float distMinusZ = CombatRules.distanceMinusHalfExtents(centerDist, absDz,
            actor.halfY, playerHalfY, true);
        float waterLevel = currentCell != null ? currentCell.waterLevel : -1f;
        boolean hasWater = currentCell != null && currentCell.hasWater;
        boolean enemyWading = WaterRules.isWading(playerZ, playerHalfZ, waterLevel, hasWater);
        boolean enemySwimming = WaterRules.isSwimming(playerZ, playerHalfZ, waterLevel, hasWater);
        boolean actorSwimming = WaterRules.isSwimming(actor.tesPos[2], actor.halfZ, waterLevel, hasWater);
        boolean awarenessPassed = !hidden || awarenessOfPlayer(actor, false);
        boolean enemyWaterWalking = effectAggregate(playerEffects, MagicRules.EFFECT_WATER_WALKING) > 0
            && enemyWading;
        return CombatRules.canFight(hidden, awarenessPassed,
            pureWater, enemyWading,
            maxAtk, boundsDist, absDz, losClear,
            pureLand, enemyWaterWalking,
            pureFly, enemySwimming,
            bipedal || !canFly, effectAggregate(playerEffects, MagicRules.EFFECT_LEVITATE) > 0,
            actor.tesPos[2], playerZ, currentCell != null && !currentCell.interior, terrain,
            canWalk, bipedal,
            effectAggregate(actor.effects, MagicRules.EFFECT_LEVITATE) > 0, actorSwimming,
            distMinusZ);
    }

    /**
     * Hostile step in place of the package walk, copied from {@link #follow}:
     * chase the player feet, stand and strike inside reach. The package stack
     * is untouched, so going passive resumes the front package.
     */
    // OpenMW AiCombat::execute/attack (aicombat.cpp @ f4bec41):
    // prepareNextAction rates potions, enchanted items, weapons, and
    // spells (selectCombatAction) and canFight gates every attack
    // (canFightNow). The flee decision reads the selection's
    // anti-flee rating. Attack decisions run only on reaction
    // ticks (aitimer.hpp @ f4bec41) with the cooldown stepping by
    // the nominal 0.25s; chase and turn stay per-frame. Melee swings
    // run the SwingTimingRules wind-up/release/hit-key machine
    // (updatePendingSwing, per frame); a swing whose clips or keys
    // are missing resolves at once (legacySwingHit).
    // Ledgers: docs/parity/apps_openmw_mwmechanics_aicombat.cpp.md and
    // docs/parity/apps_openmw_mwmechanics_aicombataction.cpp.md.
    /** Strength for the immediate paths (ranged draw, legacy melee fallback); timed melee samples at release. */
    private void sampleAttackStrength(NpcActor actor) {
        actor.strengthTarget = combatRng.nextFloat();
        actor.sampledStrength = actor.creature
            ? Math.min(1.0f, 0.1f + combatRng.nextFloat())
            : actor.strengthTarget;
    }

    private void combatStep(NpcActor actor, float dt, float scale) {
        actor.moving = false;
        actor.moved = 0f;
        // OpenMW aitimer.hpp:9-29 @ f4bec41 (AiReactionTimer, deviation 0.1):
        // attack decisions run only on elapsed ticks.
        if (actor.reactionTimer == null) {
            actor.reactionTimer = new DeviatingPeriodicTimer(CombatRules.AI_REACTION_TIME, 0.1f,
                DeviatingPeriodicTimer.deviate(0f, 0.1f, combatRng));
        }
        boolean reactionElapsed = actor.reactionTimer.update(dt, combatRng)
            == DeviatingPeriodicTimer.Status.ELAPSED;
        // Combat target position in TES coords: the non-player target
        // when HostileTargetRules chose one, else the player. Every
        // read below aims at this point (AiCombat target,
        // aicombat.cpp:118 @ f4bec41).
        NpcActor combatFoe = actor.combatTarget;
        boolean foeIsPlayer = combatFoe == null || combatFoe.dead || combatFoe.vitals.dead();
        float foeX = foeIsPlayer ? playerX : combatFoe.tesPos[0];
        float foeY = foeIsPlayer ? playerY : combatFoe.tesPos[1];
        float foeZ = foeIsPlayer ? playerZ : combatFoe.tesPos[2];
        float foeHalfY = foeIsPlayer ? playerHalfY : combatFoe.halfY;
        if (reactionElapsed) {
            // OpenMW aicombat.cpp:275 @ f4bec41: last target position each tick.
            actor.lastAimX = foeX;
            actor.lastAimY = foeZ + 64f * (foeIsPlayer ? 1f : combatFoe.sz);
            actor.lastAimZ = -foeY;
        }
        if (actor.castCooldownLeft > 0f) {
            actor.castCooldownLeft -= dt;
        }
        if (actor.losBlockedLeft > 0f) {
            actor.losBlockedLeft -= dt;
        }
        if (actor.losTimer > 0f) {
            actor.losTimer -= dt;
        }
        if (actor.combatMoveTimer > 0f) {
            actor.combatMoveTimer -= dt;
            if (actor.combatMoveTimer <= 0f) {
                actor.combatMoveStrafe = 0f;
            }
        }
        float dx = foeX - actor.tesPos[0];
        float dy = foeY - actor.tesPos[1];
        float reach = (float) actorReach(actor);
        float strikeRange = reach;
        // OpenMW isInMeleeReach (combat.cpp:602-606 @ f4bec41): bounds
        // distance and height difference, both strict against reach.
        float dzToPlayer = foeZ - actor.tesPos[2];
        float centerDist = (float) Math.sqrt(dx * dx + dy * dy + dzToPlayer * dzToPlayer);
        float boundsDist = CombatRules.distanceToBounds(centerDist, actor.halfY, foeHalfY);
        boolean inRange = CombatRules.isInMeleeReach(Math.abs(dzToPlayer), boundsDist, reach);
        if (actor.actionCooldownLeft > 0f) {
            actor.actionCooldownLeft -= dt;
        }
        if (reactionElapsed && actor.actionCooldownLeft <= 0f && actor.attackCooldownLeft <= 0f
            && actor.castCooldownLeft <= 0f && !hitPoseLocked(actor)) {
            selectCombatAction(actor, boundsDist);
        }
        if (updateFleeing(actor, dt, scale, boundsDist, reactionElapsed)) {
            return;
        }
        boolean mayFight = canFightNow(actor, boundsDist, centerDist, Math.abs(dzToPlayer));
        if (!mayFight) {
            stopAttack(actor);
        }
        if (actor.swing != null) {
            updatePendingSwing(actor);
        }
        if (inRange && mayFight) {
            // OpenMW aicombat.cpp:533-578 @ f4bec41 startCombatMove: melee
            // dodge sidesteps (player flanking past 45 degrees, or a
            // quarter-chance inside reach). Java has no player weapon
            // reach here; the actor's reach stands in for the target's.
            if (actor.combatMoveStrafe == 0f && actor.combatMoveTimer <= 0f && !actor.creature) {
                float angleToPlayer = Math.abs(wrapPi((float) Math.atan2(dx, dy) - actor.yaw));
                float moveDuration = 0f;
                if (angleToPlayer > (float) (Math.PI / 4)) {
                    moveDuration = 0.2f;
                } else if (boundsDist <= reach && combatRng.nextFloat() < 0.25f) {
                    moveDuration = 0.1f + 0.1f * combatRng.nextFloat();
                }
                if (moveDuration > 0f) {
                    actor.combatMoveStrafe = combatRng.nextFloat() < 0.5f ? 1f : -1f;
                    actor.combatMoveTimer = moveDuration;
                }
            }
            if (actor.combatMoveStrafe != 0f) {
                float sideX = (float) Math.cos(actor.yaw) * actor.combatMoveStrafe * 96f;
                float sideY = -(float) Math.sin(actor.yaw) * actor.combatMoveStrafe * 96f;
                if (!actor.walking) {
                    armWalkTo(actor, actor.tesPos[0] + sideX, actor.tesPos[1] + sideY, actor.tesPos[2]);
                }
                if (actor.walking) {
                    stepPath(actor, dt, scale);
                }
                turnToward(actor, (float) Math.atan2(dx, dy), dt, TURN_EPS_MELEE);
                return;
            }
            if (actor.walking) {
                beginStand(actor);
            }
            turnToward(actor, (float) Math.atan2(dx, dy), dt, TURN_EPS_MELEE);
            // OpenMW aicombat.cpp:645-684 @ f4bec41 (startAttackIfReady):
            // on a tick, fire when the cooldown ran out, else step it
            // by the nominal reaction time. Frozen between ticks.
            if (reactionElapsed) {
                if (actor.creature && actor.castCooldownLeft <= 0f && currentCell != null
                        && actor.selectedActionKind == CombatRules.ACTION_SPELL) {
                    // aicombataction.cpp:256-289 @ f4bec41: touch/self
                    // spells fire inside rangeAttack, ahead of the strike.
                    EsmSpell creatureSpell = currentCell.spells.get(
                        actor.selectedSpellId.toLowerCase(Locale.ROOT));
                    if (creatureSpell != null) {
                        CreatureCast.Delivery delivery = CreatureCast.primaryDelivery(
                            MagicRules.getRangeTypes(creatureSpell.effects));
                        if (delivery == CreatureCast.Delivery.TOUCH
                                || delivery == CreatureCast.Delivery.SELF) {
                            fireCreatureCast(actor, creatureSpell);
                            actor.castCooldownLeft = CAST_COOLDOWN_SECONDS;
                            return;
                        }
                    }
                }
                if (actor.attackCooldownLeft <= 0f) {
                    if (actor.swing == null && !hitPoseLocked(actor)
                        && CombatRules.inHitArc(Math.sin(actor.yaw), Math.cos(actor.yaw), dx, dy)
                        && swingContactOk(actor)) {
                        startMeleeSwing(actor);
                    }
                } else {
                    actor.attackCooldownLeft -= CombatRules.AI_REACTION_TIME;
                }
            }
            return;
        }
        if (mayFight && actor.castCooldownLeft <= 0f && currentCell != null
            && (actor.selectedActionKind == CombatRules.ACTION_SPELL
                || (!actor.creature && actor.npcRecord != null
                    && actor.selectedActionKind == CombatRules.ACTION_ENCHANTED_ITEM))) {
            float dist2 = dx * dx + dy * dy;
            float chestZ = actor.tesPos[2] + 64f * actor.sz;
            boolean viaSpell = actor.selectedActionKind == CombatRules.ACTION_SPELL;
            EsmSpell spell = viaSpell
                ? currentCell.spells.get(actor.selectedSpellId.toLowerCase(Locale.ROOT)) : null;
            EsmEnchantment enchant = null;
            java.util.List<EsmEffect> castLines = null;
            if (viaSpell && spell != null) {
                castLines = spell.effects;
            } else if (!viaSpell) {
                EsmObject item = currentCell.objects.get(actor.selectedItemId.toLowerCase(Locale.ROOT));
                if (item != null && item.enchantId != null && !item.enchantId.isEmpty()) {
                    enchant = currentCell.enchants.get(item.enchantId.toLowerCase(Locale.ROOT));
                }
                if (enchant != null) {
                    castLines = enchant.effects;
                }
            }
            if (castLines != null) {
                int types = MagicRules.getRangeTypes(castLines);
                // OpenMW aicombataction.cpp:61-68 @ f4bec41 ActionSpell
                // range: touch stops at 128, other ranges at 1024.
                float standoff = CombatRules.suggestCombatRange((types & MagicRules.RANGE_TOUCH) != 0);
                boolean clear = standClear(actor, chestZ, dist2, strikeRange, standoff);
                boolean selfNear = inRange
                    && (types & (MagicRules.RANGE_SELF | MagicRules.RANGE_TOUCH)) != 0;
                if (clear || selfNear) {
                    if (!selfNear && shouldBackUp(actor, boundsDist)) {
                        backUpStep(actor, dt, scale, dx, dy);
                        return;
                    }
                    if (actor.walking) {
                        beginStand(actor);
                    }
                    turnToward(actor, (float) Math.atan2(dx, dy), dt);
                    if (reactionElapsed && !hitPoseLocked(actor)
                        && CombatRules.inArc(Math.sin(actor.yaw), Math.cos(actor.yaw), dx, dy)) {
                        if (viaSpell) {
                            if (actor.creature) {
                                fireCreatureCast(actor, spell);
                            } else {
                                fireCast(actor, spell);
                            }
                        } else {
                            fireEnchantCast(actor, enchant, actor.selectedItemId);
                        }
                        // aicombataction.hpp:63 @ f4bec41: enchanted-item
                        // actions cool down 0.75s. Spell branch keeps the
                        // 2s stand-in: ActionSpell's cooldown is 0 upstream
                        // but its cadence comes from the cast animation,
                        // which has no equivalent timer here yet.
                        actor.castCooldownLeft = viaSpell ? CAST_COOLDOWN_SECONDS
                            : CombatRules.ACTION_ENCHANTED_ITEM_COOLDOWN_SECONDS;
                    }
                    return;
                }
            }
        }
        if (!actor.creature && mayFight && actor.selectedActionKind == CombatRules.ACTION_WEAPON
            && actor.rangedWeaponObj != null && actor.ammoLeft > 0) {
            float dist2 = dx * dx + dy * dy;
            float chestZ = actor.tesPos[2] + 64f * actor.sz;
            // OpenMW aicombataction.cpp:315-426 @ f4bec41
            // getMaxAttackDistance, ranged branch: fProjectileMaxSpeed
            // times the ammunition speed. A thrown stack has no ammo
            // slot item, so its band carries no speed term
            // (aicombataction.cpp:397-405 @ f4bec41).
            boolean thrown = CombatRules.isThrownWeaponType(actor.rangedWeaponObj.weaponType);
            float maxAttack = thrown ? EnemyThrowRules.thrownMaxAttackDistance()
                : CombatRules.maxAttackDistance(actor.rangedWeaponObj.weaponReach, true,
                    actor.ammoObj != null ? actor.ammoObj.weaponSpeed : 1f, false, 0f, false, false);
            // EnemyThrowRules owns the throw verdict (band, stack,
            // line of sight); anything but THROW falls through to the
            // chase below, and a spent stack re-selects next tick.
            boolean mayThrow = !thrown || EnemyThrowRules.decide(
                actor.rangedWeaponObj.weaponType, actor.ammoLeft, boundsDist,
                Math.abs(dzToPlayer), maxAttack, !losBlockedNow(actor, chestZ, combatFoe), inRange).action
                == EnemyThrowRules.Action.THROW;
            boolean clear = standClear(actor, chestZ, dist2, strikeRange, maxAttack);
            if (clear && mayThrow) {
                if (shouldBackUp(actor, boundsDist)) {
                    backUpStep(actor, dt, scale, dx, dy);
                    return;
                }
                if (actor.walking) {
                    beginStand(actor);
                }
                turnToward(actor, (float) Math.atan2(dx, dy), dt);
                // OpenMW aicombat.cpp:645-684 @ f4bec41 (startAttackIfReady).
                if (reactionElapsed) {
                    if (actor.attackCooldownLeft <= 0f) {
                        if (!hitPoseLocked(actor)
                            && CombatRules.inArc(Math.sin(actor.yaw), Math.cos(actor.yaw), dx, dy)) {
                            sampleAttackStrength(actor);
                            fireRanged(actor);
                            actor.attackCooldownLeft = (float) rangedCooldown(actor);
                        }
                    } else {
                        actor.attackCooldownLeft -= CombatRules.AI_REACTION_TIME;
                    }
                }
                return;
            }
        }
        float adx = foeX - actor.combatAimX;
        float ady = foeY - actor.combatAimY;
        if (!actor.walking || adx * adx + ady * ady > 128f * 128f) {
            actor.combatAimX = foeX;
            actor.combatAimY = foeY;
            armWalkTo(actor, foeX, foeY, foeZ);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
        turnToward(actor, (float) Math.atan2(dx, dy), dt, TURN_EPS_MELEE);
    }

    /** GL chest point of this actor's combat target (player by default), into {@code out}. */
    private void combatTargetChestGl(NpcActor actor, float[] out) {
        NpcActor foe = actor.combatTarget;
        if (foe == null || foe.dead || foe.vitals.dead()) {
            out[0] = playerX;
            out[1] = playerZ + 64f;
            out[2] = -playerY;
        } else {
            out[0] = foe.tesPos[0];
            out[1] = foe.tesPos[2] + 64f * foe.sz;
            out[2] = -foe.tesPos[1];
        }
    }

    /**
     * One full-draw NPC shot at the combat target chest with OpenMW aim lead
     * (aicombat.cpp:751-816 @ f4bec41), no gravity compensation. The shot queues here and
     * the cell builder spawns it into the pool right after this update.
     * One ammo unit leaves both this actor and the record counts, so
     * corpse loot cannot resurrect it.
     */
    private void fireRanged(NpcActor actor) {
        actor.drawState = CombatRules.DRAW_WEAPON;
        setHeldStance(actor, true);
        actor.bowHeld = false;
        CombatRules.Fighter att = rangedAttackerFighter(actor, actor.sampledStrength);
        ItemUnit rangedUnit = actor.rangedWeaponObj == null ? null : unitFor(actor, actor.rangedWeaponObj);
        double normalized = actor.rangedWeaponObj != null
            ? (rangedUnit != null ? unitHealthNormalized(actor.rangedWeaponObj, rangedUnit)
                : CombatRules.itemHealthNormalized(actor.rangedWeaponObj,
                    instanceFor(actor, actor.rangedWeaponObj)))
            : 1.0;
        // combat.cpp:253-261 @ f4bec41: projectileHit sums the
        // weapon and projectile chop interpolations; for a thrown
        // weapon the two are the same record (weaponanimation.cpp:
        // 137-143 @ f4bec41), so its chop applies twice.
        boolean thrown = actor.rangedWeaponObj != null
            && CombatRules.isThrownWeaponType(actor.rangedWeaponObj.weaponType);
        double raw = thrown
            ? CombatRules.thrownDamage(actor.rangedWeaponObj,
                actor.sampledStrength, att.strength)
            : CombatRules.rangedDamage(actor.rangedWeaponObj, actor.ammoObj,
                actor.sampledStrength, att.strength, normalized);
        actor.vitals.fatigue = Math.max(0f,
            actor.vitals.fatigue - (float) CombatRules.attackFatigueCost(att));
        if (!playRangedAnim(actor, actor.rangedWeaponObj, true)) {
            playRangedAnim(actor, actor.rangedWeaponObj, false);
        }
        // character.cpp:1259-1268 @ f4bec41: bow/crossbow (Ranged) never swishes; a thrown weapon still does.
        playPositionalCombatSound(actor.creature ? null : actor.rangedWeaponObj,
            io.github.jvmmw.esm.CombatSoundRules.Kind.SWING, false,
            !actor.creature && actor.stats != null && actor.stats.isWerewolf(), false, null,
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2],
            io.github.jvmmw.esm.CombatSoundRules.swingVolume(actor.sampledStrength),
            io.github.jvmmw.esm.CombatSoundRules.swingPitch(actor.sampledStrength));
        float sx = actor.tesPos[0];
        float sy = actor.tesPos[2] + 64f * actor.sz;
        float sz = -actor.tesPos[1];
        combatTargetChestGl(actor, aimGlScratch);
        float dx = aimGlScratch[0] - sx;
        float dy = aimGlScratch[1] - sy;
        float dz = aimGlScratch[2] - sz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            return;
        }
        // weaponanimation.cpp:133-135 @ f4bec41: thrown speed rides
        // the fThrownWeapon band; bows ride fProjectileMin/MaxSpeed.
        float speed = (float) CombatRules.projectileSpeed(actor.sampledStrength, thrown);
        CombatRules.aimDirToMovingTarget(dx, dy, dz,
            actor.lastAimX, actor.lastAimY, actor.lastAimZ,
            aimGlScratch[0], aimGlScratch[1], aimGlScratch[2],
            CombatRules.AI_REACTION_TIME, speed, aimOut);
        actor.lastAimX = aimGlScratch[0];
        actor.lastAimY = aimGlScratch[1];
        actor.lastAimZ = aimGlScratch[2];
        float alen = (float) Math.sqrt(aimOut[0] * aimOut[0] + aimOut[1] * aimOut[1] + aimOut[2] * aimOut[2]);
        if (alen < 1e-6f) {
            return;
        }
        float ux = aimOut[0] / alen;
        float uy = aimOut[1] / alen;
        float uz = aimOut[2] / alen;
        queueShot(actor, sx + ux * 48f, sy + uy * 48f, sz + uz * 48f,
            ux * speed, uy * speed, uz * speed, raw, att);
        // weaponanimation.cpp:143 @ f4bec41: one unit leaves per
        // throw (thrown: the weapon stack itself, named by ammoItemId
        // since equipSelectedWeapon folds it into the ammo fields).
        actor.ammoLeft = Math.max(0, actor.ammoLeft - 1);
        if (!actor.ammoItemId.isEmpty()) {
            consumeLootUnit(actor, actor.ammoItemId);
        }
    }

    /** First known spell this caster can actually throw: resolves, has a target line, affordable, and a live cast chance. */
    private EsmSpell pickCastSpell(NpcActor actor) {
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        fillSchoolScratch(actor);
        double willpower = npcWillpower(actor);
        double luck = npcLuck(actor);
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        double sound = effectAggregate(actor.effects, MagicRules.EFFECT_SOUND);
        double silence = effectAggregate(actor.effects, MagicRules.EFFECT_SILENCE);
        for (String id : actor.spells.getSpells()) {
            EsmSpell spell = currentCell.spells.get(id);
            if (spell == null || !hasTargetLine(spell)) {
                continue;
            }
            if (spell.type == EsmSpell.TYPE_POWER && !actor.spells.canUsePower(id, hoursPassedNow)) {
                continue;
            }
            if (MagicRules.spellCost(spell, mgefs) > actor.vitals.magicka) {
                continue;
            }
            double chance = MagicRules.castChance(spell, mgefs, schoolScratch, willpower, luck,
                fatigueTerm, sound, silence, actor.vitals.magicka);
            if (chance > 0) {
                return spell;
            }
        }
        return null;
    }

    /**
     * Creature cast firing (aicombataction.cpp @ f4bec41): bolt-range
     * spells reuse the NPC fireCast path; self lines land on the caster
     * and touch lines on the player, each behind the same pay and roll.
     */
    private void fireCreatureCast(NpcActor actor, EsmSpell spell) {
        CreatureCast.Delivery delivery = CreatureCast.primaryDelivery(
            MagicRules.getRangeTypes(spell.effects));
        if (delivery == null) {
            return;
        }
        if (delivery == CreatureCast.Delivery.BOLT) {
            fireCast(actor, spell);
            return;
        }
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        fillSchoolScratch(actor);
        double willpower = npcWillpower(actor);
        double luck = npcLuck(actor);
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        double sound = effectAggregate(actor.effects, MagicRules.EFFECT_SOUND);
        double silence = effectAggregate(actor.effects, MagicRules.EFFECT_SILENCE);
        double magicka = actor.vitals.magicka;
        int cost = MagicRules.spellCost(spell, mgefs);
        boolean powerReady = spell.type != EsmSpell.TYPE_POWER || actor.spells == null
            || actor.spells.canUsePower(spell.id, hoursPassedNow);
        double chance = MagicRules.castChance(spell, mgefs, schoolScratch, willpower, luck,
            fatigueTerm, sound, silence, magicka, powerReady);
        actor.vitals.magicka = Math.max(0f, actor.vitals.magicka - cost);
        float castFatigueLoss = cost * (MagicRules.FATIGUE_SPELL_BASE + 0f * MagicRules.FATIGUE_SPELL_MULT);
        actor.vitals.fatigue = Math.max(0f, actor.vitals.fatigue - castFatigueLoss);
        playCastAnim(actor, firstRangeName(spell));
        float castFx = (float) Math.sin(actor.yaw);
        float castFz = -(float) Math.cos(actor.yaw);
        float fx = actor.tesPos[0] + castFx * 48f;
        float fy = actor.tesPos[2] + 64f * actor.sz;
        float fz = -actor.tesPos[1] + castFz * 48f;
        if (combatRng.nextInt(100) >= chance) {
            queueFizzle(fx, fy, fz);
            return;
        }
        if (spell.type == EsmSpell.TYPE_POWER && actor.spells != null) {
            actor.spells.usePower(spell.id, hoursPassedNow);
        }
        queueFlash(fx, fy, fz, ProjectilePool.spellElement(spell));
        MagicRules.Caster caster = new MagicRules.Caster(willpower, luck, fatigueTerm, 100.0);
        if (delivery == CreatureCast.Delivery.SELF) {
            applyFiltered(actor.effects, spell.effects, 0, mgefs, spell.id, caster,
                actorTarget(actor), null, null, -1, false, actorRef(actor), "", false);
        } else if (actor.combatTarget != null && !actor.combatTarget.dead
                && !actor.combatTarget.vitals.dead()) {
            // Touch lines on a non-player combat target land on its list.
            NpcActor foe = actor.combatTarget;
            applyFiltered(foe.effects, spell.effects, 1, mgefs, spell.id, caster,
                actorTarget(foe), actor.effects, actorTarget(actor), -1, false,
                actorRef(actor), "", false);
            noteAttacker(foe, actor);
        } else {
            applyFiltered(playerEffects, spell.effects, 1, mgefs, spell.id, caster,
                playerTarget(false), actor.effects, actorTarget(actor), -1, false,
                actorRef(actor), "", false);
        }
    }

    /**
     * One cast attempt at the player chest with OpenMW aim lead: pay at cast
     * start, then roll. A failed roll spends the magicka and fires
     * nothing; the combat step sets the cooldown either way. Balanced
     * combat does not guarantee the roll (phase 84 ruling).
     */
    private void fireCast(NpcActor actor, EsmSpell spell) {
        actor.drawState = CombatRules.DRAW_SPELL;
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        fillSchoolScratch(actor);
        double willpower = npcWillpower(actor);
        double luck = npcLuck(actor);
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        double sound = effectAggregate(actor.effects, MagicRules.EFFECT_SOUND);
        double silence = effectAggregate(actor.effects, MagicRules.EFFECT_SILENCE);
        double magicka = actor.vitals.magicka;
        int cost = MagicRules.spellCost(spell, mgefs);
        boolean powerReady = spell.type != EsmSpell.TYPE_POWER || actor.spells == null
            || actor.spells.canUsePower(spell.id, hoursPassedNow);
        double uncapped = MagicRules.uncappedCastChance(spell, mgefs, schoolScratch, willpower, luck,
            fatigueTerm, sound, silence, magicka, false, powerReady);
        double chance = MagicRules.castChance(spell, mgefs, schoolScratch, willpower, luck,
            fatigueTerm, sound, silence, magicka, powerReady);
        actor.vitals.magicka = Math.max(0f, actor.vitals.magicka - cost);
        // OpenMW worldimp.cpp:2854-2863 @ f4bec41: cast fatigue loss (0 in vanilla data).
        float castFatigueLoss = cost * (MagicRules.FATIGUE_SPELL_BASE + 0f * MagicRules.FATIGUE_SPELL_MULT);
        actor.vitals.fatigue = Math.max(0f, actor.vitals.fatigue - castFatigueLoss);
        playCastAnim(actor, firstRangeName(spell));
        float castFx = (float) Math.sin(actor.yaw);
        float castFz = -(float) Math.cos(actor.yaw);
        float fx = actor.tesPos[0] + castFx * 48f;
        float fy = actor.tesPos[2] + 64f * actor.sz;
        float fz = -actor.tesPos[1] + castFz * 48f;
        if (combatRng.nextInt(100) >= chance) {
            queueFizzle(fx, fy, fz);
            return;
        }
        // OpenMW spellcasting.cpp:424-426 @ f4bec41: stamp spent powers.
        if (spell.type == EsmSpell.TYPE_POWER && actor.spells != null) {
            actor.spells.usePower(spell.id, hoursPassedNow);
        }
        queueFlash(fx, fy, fz, ProjectilePool.spellElement(spell));
        float sx = actor.tesPos[0];
        float sy = actor.tesPos[2] + 64f * actor.sz;
        float sz = -actor.tesPos[1];
        combatTargetChestGl(actor, aimGlScratch);
        float dx = aimGlScratch[0] - sx;
        float dy = aimGlScratch[1] - sy;
        float dz = aimGlScratch[2] - sz;
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) {
            return;
        }
        float speed = (float) MagicRules.boltSpeed(MagicRules.TARGET_SPELL_MAX_SPEED,
            MagicRules.averageMgefSpeed(spell.effects, mgefs));
        // OpenMW aims spells at fTargetSpellMaxSpeed (weapType 0 branch).
        CombatRules.aimDirToMovingTarget(dx, dy, dz,
            actor.lastAimX, actor.lastAimY, actor.lastAimZ,
            aimGlScratch[0], aimGlScratch[1], aimGlScratch[2],
            CombatRules.AI_REACTION_TIME, (float) MagicRules.TARGET_SPELL_MAX_SPEED, aimOut);
        actor.lastAimX = aimGlScratch[0];
        actor.lastAimY = aimGlScratch[1];
        actor.lastAimZ = aimGlScratch[2];
        float alen = (float) Math.sqrt(aimOut[0] * aimOut[0] + aimOut[1] * aimOut[1] + aimOut[2] * aimOut[2]);
        if (alen < 1e-6f) {
            return;
        }
        float ux = aimOut[0] / alen;
        float uy = aimOut[1] / alen;
        float uz = aimOut[2] / alen;
        queueBoltShot(actor, sx + ux * 48f, sy + uy * 48f, sz + uz * 48f,
            ux * speed, uy * speed, uz * speed, spell, mgefs,
            (float) willpower, (float) luck, (float) fatigueTerm, (float) uncapped);
    }

    private void queueBoltShot(NpcActor actor, float px, float py, float pz, float vx, float vy, float vz,
                               EsmSpell spell, EsmMagicEffect[] mgefs, float casterWillpower,
                               float casterLuck, float casterFatigueTerm, float casterUncapped) {
        if (pendingShotCount >= PENDING_SHOTS) {
            return;
        }
        int i = pendingShotCount++;
        pendingShotPos[i * 3] = px;
        pendingShotPos[i * 3 + 1] = py;
        pendingShotPos[i * 3 + 2] = pz;
        pendingShotVel[i * 3] = vx;
        pendingShotVel[i * 3 + 1] = vy;
        pendingShotVel[i * 3 + 2] = vz;
        pendingShotRaw[i] = 0;
        pendingShotSkill[i] = 0;
        pendingShotAgility[i] = 0;
        pendingShotLuck[i] = 0;
        pendingShotStrength[i] = 0;
        pendingShotFatigueTerm[i] = 1f;
        pendingShotWeaponWeight[i] = 0f;
        pendingShotDraw[i] = 0f;
        pendingShotFortifyAttack[i] = 0f;
        pendingShotBlind[i] = 0f;
        pendingShotShooter[i] = actor.placed;
        pendingShotAmmo[i] = null;
        pendingShotWeapon[i] = null;
        pendingShotSpell[i] = spell;
        pendingShotMgefs[i] = mgefs;
        pendingShotCasterWillpower[i] = casterWillpower;
        pendingShotCasterLuck[i] = casterLuck;
        pendingShotCasterFatigue[i] = casterFatigueTerm;
        pendingShotCasterUncapped[i] = casterUncapped;
    }

    private void queueShot(NpcActor actor, float px, float py, float pz, float vx, float vy, float vz,
                           double raw, CombatRules.Fighter att) {
        if (pendingShotCount >= PENDING_SHOTS) {
            return;
        }
        int i = pendingShotCount++;
        pendingShotPos[i * 3] = px;
        pendingShotPos[i * 3 + 1] = py;
        pendingShotPos[i * 3 + 2] = pz;
        pendingShotVel[i * 3] = vx;
        pendingShotVel[i * 3 + 1] = vy;
        pendingShotVel[i * 3 + 2] = vz;
        pendingShotRaw[i] = raw;
        pendingShotSkill[i] = att.skill;
        pendingShotAgility[i] = att.agility;
        pendingShotLuck[i] = att.luck;
        pendingShotStrength[i] = att.strength;
        pendingShotFatigueTerm[i] = (float) att.fatigueTerm;
        pendingShotWeaponWeight[i] = (float) att.weaponWeight;
        pendingShotDraw[i] = (float) att.attackStrength;
        pendingShotFortifyAttack[i] = (float) att.fortifyAttack;
        pendingShotBlind[i] = (float) att.blind;
        pendingShotShooter[i] = actor.placed;
        pendingShotAmmo[i] = actor.ammoObj;
        pendingShotWeapon[i] = actor.rangedWeaponObj;
        pendingShotSpell[i] = null;
        pendingShotMgefs[i] = null;
        pendingShotCasterWillpower[i] = 0f;
        pendingShotCasterLuck[i] = 0f;
        pendingShotCasterFatigue[i] = 1f;
        pendingShotCasterUncapped[i] = 100f;
    }

    /** App-supplied positional combat sound sink, wired by the cell builder; null = silent. */
    private java.util.function.Consumer<io.github.jvmmw.esm.CombatSoundRules.PositionalPlay> positionalCombatSoundSink;

    public void setPositionalCombatSoundSink(
            java.util.function.Consumer<io.github.jvmmw.esm.CombatSoundRules.PositionalPlay> sink) {
        positionalCombatSoundSink = sink;
    }

    /** One keyed loop want (WolfRun): empty path stops the loop. */
    public record LoopPlay(String key, String path, float gain, float pan) {
    }

    /** App-supplied keyed loop sink, wired by the cell builder; null = silent. */
    private java.util.function.Consumer<LoopPlay> loopSoundSink;

    public void setLoopSoundSink(java.util.function.Consumer<LoopPlay> sink) {
        loopSoundSink = sink;
    }

    /**
     * WolfRun loop want for one NPC actor (character.cpp:1506-1516
     * @ f4bec41): emitted every frame while alive (empty want stops),
     * positional like playKfSound. Avatar/player handled app-side.
     */
    private void tickWolfRunLoop(NpcActor actor) {
        if (loopSoundSink == null || actor == null || actor.creature
                || actor == playerAvatar || actor == firstPersonAvatar) {
            return;
        }
        String key = "npc:" + actor.refKey;
        boolean running = !actor.dead
            && (actorInCombat(actor) || actor.arrestPending) && actor.moving;
        int weaponType = actor.drawState == CombatRules.DRAW_NONE ? -1
            : actor.drawState == CombatRules.DRAW_SPELL ? -2
            : actor.weaponObj != null ? actor.weaponObj.weaponType : -3;
        String id = io.github.jvmmw.esm.CombatSoundRules.werewolfRunSound(
            actor.stats != null && actor.stats.isWerewolf(), running,
            actorSwimmingForAnim(actor), weaponType);
        io.github.jvmmw.esm.EsmSound row = id.isEmpty() || currentCell == null ? null
            : currentCell.sounds.get(id.toLowerCase(java.util.Locale.ROOT));
        if (row == null) {
            loopSoundSink.accept(new LoopPlay(key, "", 0f, 0f));
            return;
        }
        float minD = io.github.jvmmw.esm.CombatSoundRules.decodedMinDistance(row,
            gmstFloat("faudiodefaultmindistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE));
        float maxD = io.github.jvmmw.esm.CombatSoundRules.decodedMaxDistance(row,
            gmstFloat("faudiodefaultmaxdistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE), minD);
        double dx = actor.tesPos[0] - playerX;
        double dy = actor.tesPos[1] - playerY;
        double dz = actor.tesPos[2] - playerZ;
        float gain = io.github.jvmmw.esm.CombatSoundRules.distanceGain(
            Math.sqrt(dx * dx + dy * dy + dz * dz), minD, maxD) * row.decodedVolume();
        float pan = io.github.jvmmw.esm.CombatSoundRules.panFor(playerX, playerY,
            playerFwdX, playerFwdY, actor.tesPos[0], actor.tesPos[1]);
        loopSoundSink.accept(new LoopPlay(key,
            io.github.jvmmw.mwscript.SoundExtensions.correctSoundPath(row.sound), gain, pan));
    }

    /**
     * KF {@code sound:} key dispatch for one idle advance
     * (animation.cpp:1378-1382, loop-wrap burst :1390-1395 @ f4bec41):
     * keys in (prev, now] fire; a wrap fires (prev, loopStop] then
     * [loopStart, now] via the nextDown leg. Silent without a KF.
     */
    private void emitKfSounds(NpcActor actor, float prevTime, boolean wrapped) {
        if (actor.kf == null) {
            return;
        }
        if (wrapped) {
            for (String id : actor.kf.crossedSoundIds(prevTime, actor.idle.loopStop)) {
                playKfSound(id, actor);
            }
            emitFootsteps(actor, prevTime, actor.idle.loopStop);
            for (String id : actor.kf.crossedSoundIds(
                    Math.nextDown(actor.idle.loopStart), actor.idle.time)) {
                playKfSound(id, actor);
            }
            emitFootsteps(actor, Math.nextDown(actor.idle.loopStart), actor.idle.time);
        } else {
            for (String id : actor.kf.crossedSoundIds(prevTime, actor.idle.time)) {
                playKfSound(id, actor);
            }
            emitFootsteps(actor, prevTime, actor.idle.time);
        }
    }

    /** KF {@code soundgen:} stride keys in (fromExclusive, toInclusive]. */
    private void emitFootsteps(NpcActor actor, float fromExclusive, float toInclusive) {
        for (io.github.jvmmw.esm.FootstepRules.SoundGenKey key
                : io.github.jvmmw.esm.FootstepRules.crossedSoundGenKeys(
                    actor.kf.textKeys, fromExclusive, toInclusive)) {
            playFootstep(key, actor);
        }
    }

    /**
     * Footstep resolution + positional play (character.cpp:1025-1064,
     * npc.cpp:1184-1241 @ f4bec41). Stance-run is not sourced (no
     * per-actor run-stance state here); water surface reads as
     * swimming (no depth split); creature rows come from the
     * cell SNDG map (Batch AO). Fail-open throughout.
     */
    private void playFootstep(io.github.jvmmw.esm.FootstepRules.SoundGenKey key, NpcActor actor) {
        if (key == null || key.silent() || positionalCombatSoundSink == null
                || currentCell == null || actor == null) {
            return;
        }
        boolean avatar = actor == playerAvatar || actor == firstPersonAvatar;
        boolean swimming = actorSwimmingForAnim(actor);
        if (actor.creature) {
            String id = io.github.jvmmw.esm.FootstepRules.resolveCreatureSound(
                currentCell.soundGens,
                actor.creaRecord == null ? null : actor.creaRecord.id,
                null, key.name(), false, swimming, !swimming, combatRng);
            if (!id.isEmpty()) {
                playKfSound(id, actor);
            }
            return;
        }
        boolean flying = avatar && playerAirborne && !swimming;
        boolean werewolf = avatar ? playerWerewolf
            : actor.stats != null && actor.stats.isWerewolf();
        EsmObject boots = avatar ? playerWornObject(SLOT_BOOTS)
            : actor.armorBySlot == null ? null
            : (actor.armorBySlot.get(SLOT_BOOTS) == null ? null
                : actor.armorBySlot.get(SLOT_BOOTS).obj);
        boolean weaponNone = avatar
            ? playerWornObject(io.github.jvmmw.esm.EquipRules.SLOT_CARRIED_RIGHT) == null
            : actor.weaponObj == null;
        var play = io.github.jvmmw.esm.FootstepRules.resolvePositionalNpc(key,
            flying, swimming, swimming, !flying, werewolf, false, weaponNone, boots,
            currentCell.sounds, playerX, playerY, playerZ, playerFwdX, playerFwdY,
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2],
            gmstFloat("faudiodefaultmindistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE),
            gmstFloat("faudiodefaultmaxdistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE));
        if (play != null && play.audible()) {
            positionalCombatSoundSink.accept(play);
        }
    }

    /**
     * KF {@code sound:} key playback at the actor (character.cpp:1020
     * {@code playSound3D(mPtr, id, 1.0, 1.0)} @ f4bec41): raw-id
     * positional play through the combat sound sink (the Kind-based
     * resolver cannot emit KF ids). Silent without sink/cell/record.
     */
    private void playKfSound(String soundId, NpcActor actor) {
        if (positionalCombatSoundSink == null || currentCell == null || soundId == null
                || soundId.isEmpty() || actor == null) {
            return;
        }
        io.github.jvmmw.esm.EsmSound row = currentCell.sounds.get(
            soundId.toLowerCase(java.util.Locale.ROOT));
        if (row == null) {
            return;
        }
        float minD = io.github.jvmmw.esm.CombatSoundRules.decodedMinDistance(row,
            gmstFloat("faudiodefaultmindistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE));
        float maxD = io.github.jvmmw.esm.CombatSoundRules.decodedMaxDistance(row,
            gmstFloat("faudiodefaultmaxdistance",
                io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE), minD);
        double dx = actor.tesPos[0] - playerX;
        double dy = actor.tesPos[1] - playerY;
        double dz = actor.tesPos[2] - playerZ;
        float gain = io.github.jvmmw.esm.CombatSoundRules.distanceGain(
            Math.sqrt(dx * dx + dy * dy + dz * dz), minD, maxD);
        if (gain <= 0f) {
            return;
        }
        float pan = io.github.jvmmw.esm.CombatSoundRules.panFor(playerX, playerY,
            playerFwdX, playerFwdY, actor.tesPos[0], actor.tesPos[1]);
        positionalCombatSoundSink.accept(new io.github.jvmmw.esm.CombatSoundRules.PositionalPlay(
            row.id != null && !row.id.isEmpty() ? row.id : soundId, gain, pan, 1f));
    }

    /**
     * Positional combat one-shot for one NPC event (upstream
     * playSound3D at the actor, character.cpp:3052 / combat.cpp:144-148,
     * 516, 522 @ f4bec41): resolve through CombatSoundRules at the
     * source TES position against the player listener and hand the
     * play to the cell builder sink. No sink, no cell, or a silent
     * resolve (ranged swing, landed weapon hit) plays nothing.
     */
    private void playPositionalCombatSound(EsmObject weapon, io.github.jvmmw.esm.CombatSoundRules.Kind kind,
                                           boolean bareHands, boolean werewolf, boolean healthDamage,
                                           EsmObject shield, double sourceX, double sourceY, double sourceZ,
                                           float volume, float pitch) {
        if (positionalCombatSoundSink == null || currentCell == null) {
            return;
        }
        float defaultMin = gmstFloat("faudiodefaultmindistance",
            io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MIN_DISTANCE);
        float defaultMax = gmstFloat("faudiodefaultmaxdistance",
            io.github.jvmmw.esm.CombatSoundRules.FALLBACK_MAX_DISTANCE);
        io.github.jvmmw.esm.CombatSoundRules.PositionalPlay play =
            io.github.jvmmw.esm.CombatSoundRules.resolvePositional(weapon, kind, bareHands, werewolf,
                healthDamage, shield, currentCell.sounds, combatRng, playerX, playerY, playerZ,
                playerFwdX, playerFwdY, sourceX, sourceY, sourceZ, volume, pitch, defaultMin, defaultMax);
        if (play.audible()) {
            positionalCombatSoundSink.accept(play);
        }
    }

    private float gmstFloat(String key, float fallback) {
        Object value = currentCell == null ? null : currentCell.gmsts.get(key);
        return value instanceof Number n ? n.floatValue() : fallback;
    }

    /** One actor swing at the player through the phase 79 rules. Results pend for the app drain. */
    /** Elemental shields burn the attacker (combat.cpp:346-408 @ f4bec41). */
    /** Difficulty setting source for shield scaling (combat.cpp:399 @ f4bec41); 0 until wired. */
    private IntSupplier difficultySupplier = () -> 0;

    public void setDifficultySupplier(IntSupplier difficultySupplier) {
        this.difficultySupplier = difficultySupplier == null ? () -> 0 : difficultySupplier;
    }

    // Derived-disposition pull callback (mechanicsmanagerimp.cpp:1890
    // recomputes per call upstream — no cache). Null: inline fallback.
    private java.util.function.Function<EsmNpc, Integer> derivedDispositionFn;

    public void setDerivedDispositionFn(java.util.function.Function<EsmNpc, Integer> fn) {
        this.derivedDispositionFn = fn;
    }

    private int difficultySetting() {
        return difficultySupplier.getAsInt();
    }

    private void burnAttackerWithShields(NpcActor attackerActor, CombatRules.Fighter att,
                                         List<EffectInstance> victimEffects, boolean shieldOwnerIsPlayer) {
        if (attackerActor == null || att == null || victimEffects == null) {
            return;
        }
        for (int shieldId : SHIELD_EFFECTS) {
            float magnitude = effectAggregate(victimEffects, shieldId);
            if (magnitude <= 0) {
                continue;
            }
            // combat.cpp:396-399 @ f4bec41: shield damage, then
            // scaleDamage with victim/attacker swapped (the attacker
            // takes the damage); the taker here is never the player.
            double burn = CombatRules.elementalShieldDamageScaled(magnitude, att.destructionSkill,
                att.willpower, att.luck, att.fatigueCurrent, att.fatigueMax, 0.0,
                combatRng.nextInt(100), false, shieldOwnerIsPlayer, false,
                difficultySetting(), io.github.jvmmw.actor.DifficultyScaling.DIFFICULTY_MULT);
            attackerActor.vitals.damage((float) CombatRules.reduceByArmor(burn, att.armorRating));
        }
        if (attackerActor.vitals.dead()) {
            kill(attackerActor);
        }
    }

    /**
     * When-strikes enchantment lines from an NPC weapon or
     * projectile (combat.cpp:49-69 @ f4bec41). Melee pays charge
     * through the cast window (spellcasting.cpp:303-336 @ f4bec41);
     * projectiles fire free.
     */
    private boolean applyWeaponEnchantLines(NpcActor attackerActor, List<EffectInstance> victimEffects,
                                            MagicRules.Target victimTarget, EsmObject source,
                                            CombatRules.Fighter att, boolean projectileFree) {
        if (attackerActor == null || source == null || currentCell == null
            || source.enchantId == null || source.enchantId.isEmpty()) {
            return false;
        }
        EsmEnchantment enchant = currentCell.enchants.get(source.enchantId.toLowerCase(Locale.ROOT));
        if (enchant == null || enchant.type != EsmEnchantment.WHEN_STRIKES) {
            return false;
        }
        int castCost = MagicRules.effectiveEnchantmentCastCost(enchant, currentCell.magicEffectsByIndex,
            enchantingSkill(attackerActor));
        ItemUnit chargeUnit = unitFor(attackerActor, source);
        boolean paid = chargeUnit != null
            ? spendUnitEnchantmentCharge(chargeUnit, enchant, currentCell.magicEffectsByIndex,
                castCost, projectileFree)
            : MagicRules.spendEnchantmentCharge(instanceFor(attackerActor, source), enchant,
                currentCell.magicEffectsByIndex, castCost, projectileFree, false);
        if (!paid) {
            return false;
        }
        MagicRules.Caster caster = new MagicRules.Caster(att.willpower, att.luck,
            CombatRules.fatigueTerm(att.fatigueCurrent, att.fatigueMax), 100.0);
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        applyFiltered(victimEffects, enchant.effects, 3, mgefs, enchant.id, caster, victimTarget,
            attackerActor.effects, actorTarget(attackerActor), -1, false,
            actorRef(attackerActor), source.id, false);
        applyFiltered(attackerActor.effects, enchant.effects, 0, mgefs, enchant.id, caster,
            actorTarget(attackerActor), null, null, -1, false, actorRef(attackerActor), source.id, false);
        // Area lines explode around the hit point (spellcasting.cpp:96-97
        // @ f4bec41), caster + direct victim excluded. No tracked contact
        // point on this path: victim-chest fallback via the delegate.
        float[] center = new float[3];
        NpcActor victimActor = null;
        if (victimEffects != playerEffects) {
            for (NpcActor other : actors) {
                if (other != null && other.effects == victimEffects) {
                    victimActor = other;
                    break;
                }
            }
        }
        float fbX = victimActor != null ? victimActor.tesPos[0] : playerX;
        float fbY = victimActor != null ? victimActor.tesPos[2] + 64f * victimActor.sz
            : playerZ + 64f;
        float fbZ = victimActor != null ? victimActor.tesPos[1] : -playerY;
        io.github.jvmmw.actor.BoltHitCenteringRules.meleeSplashCenterTes(Float.NaN, Float.NaN,
            Float.NaN, fbX, fbY, fbZ, center);
        splashArea(enchant.effects, enchant.id, mgefs, caster, false, castCost, 2,
            victimActor, attackerActor, victimActor != null, center[0], center[1], center[2]);
        return true;
    }

    /**
     * Disease contact onto the player (disease.hpp:26-86 @ f4bec41). The
     * carrier is never the player (upstream early-out); contracted
     * diseases reach the app through the listener, which owns the known
     * spells and the contracted message.
     */
    private void diseaseContactPlayer(NpcActor carrier) {
        if (carrier == null || carrier.spells == null || currentCell == null) {
            return;
        }
        float xferChance = DiseaseRules.DISEASE_XFER_CHANCE;
        Object gmst = currentCell.gmsts.get("fdiseasexferchance");
        if (gmst instanceof Number n) {
            xferChance = n.floatValue();
        }
        float resistCommon = effectAggregate(playerEffects, MagicRules.EFFECT_RESIST_COMMON_DISEASE);
        float weakCommon = effectAggregate(playerEffects, MagicRules.EFFECT_WEAKNESS_TO_COMMON_DISEASE);
        float resistBlight = effectAggregate(playerEffects, MagicRules.EFFECT_RESIST_BLIGHT_DISEASE);
        float weakBlight = effectAggregate(playerEffects, MagicRules.EFFECT_WEAKNESS_TO_BLIGHT_DISEASE);
        float resistCorprus = effectAggregate(playerEffects, MagicRules.EFFECT_RESIST_CORPRUS_DISEASE);
        float weakCorprus = effectAggregate(playerEffects, MagicRules.EFFECT_WEAKNESS_TO_CORPRUS_DISEASE);
        for (EsmSpell spell : knownSpellsOf(carrier)) {
            if (spell == null || spell.id == null
                    || (playerKnownSpells != null
                        && playerKnownSpells.containsKey(spell.id.toLowerCase(Locale.ROOT)))) {
                continue;
            }
            float factor = DiseaseRules.resistFactor(spell, resistCommon, weakCommon,
                resistBlight, weakBlight, resistCorprus, weakCorprus);
            if (factor < 0f) {
                continue;
            }
            if (DiseaseRules.contracts(factor, xferChance, combatRng.nextInt(10000))
                    && diseaseListener != null) {
                diseaseListener.onPlayerContracted(spell);
            }
        }
    }

    /** Corpse-loot disease contact (actionopen.cpp:28 @ f4bec41). */
    public void diseaseContactFromCorpse(SceneNode placed) {
        NpcActor carrier = byPlaced(placed);
        if (carrier != null && carrier.dead) {
            diseaseContactPlayer(carrier);
        }
    }

    private void actorStrike(NpcActor actor) {
        if (playerFighter == null) {
            return;
        }
        if (actor.weaponObj != null) {
            actor.drawState = CombatRules.DRAW_WEAPON;
        }
        CombatRules.Fighter att = attackerFighter(actor);
        // OpenMW aicombat.cpp:730-749 @ f4bec41: NPC weapon swings weight
        // slash/chop/thrust by damage averages; fists and creatures roll uniform.
        // A timed swing (actor.swing) already rolled its type, played the
        // segmented clips, and swished at release; only the resolve remains.
        int attackType = actor.swing != null ? actor.swingAttackType
            : !actor.creature && actor.weaponObj != null
                ? CombatRules.chooseBestAttack(actor.weaponObj, combatRng.nextFloat())
                : combatRng.nextInt(3);
        if (actor.swing == null) {
            playAttackAnim(actor, attackType);
        }
        double draw = actor.sampledStrength;
        if (actor.swing == null) {
            playSwingSwish(actor, draw);
        }
        double raw;
        if (actor.creature) {
            raw = CombatRules.creatureDamage(actor.creaRecord, attackType, draw, att.strength);
        } else if (actor.weaponObj != null) {
            ItemUnit weaponUnit = unitFor(actor, actor.weaponObj);
            double normalized = weaponUnit != null
                ? unitHealthNormalized(actor.weaponObj, weaponUnit)
                : CombatRules.itemHealthNormalized(actor.weaponObj, instanceFor(actor, actor.weaponObj));
            raw = CombatRules.weaponDamage(actor.weaponObj, attackType, draw, att.strength, normalized);
        } else {
            // OpenMW combat.cpp:472-508 @ f4bec41: health damage when the
            // victim is paralyzed or knocked down. Factor 2 is the
            // launcher-strength default.
            boolean victimParalyzed = effectAggregate(playerEffects, MagicRules.EFFECT_PARALYZE) > 0;
            boolean victimKnockedDown = playerEffectStats != null && playerEffectStats.getKnockedDown();
            boolean attackerWerewolf = !actor.creature && actor.stats.isWerewolf();
            raw = CombatRules.handToHandDamage(att.skill, att.strength, draw,
                victimParalyzed, victimKnockedDown, attackerWerewolf, 2, playerClawMult);
        }
        // OpenMW combat.cpp:209-222 @ f4bec41 (applyWerewolfDamageMult):
        // silver weapons bite a werewolf player harder.
        if (!actor.creature) {
            raw = CombatRules.applyWerewolfSilverMult((float) raw, att.weaponFlags, playerWerewolf);
        }
        double angle = attackAngleDeg(playerFwdX, playerFwdY,
            actor.tesPos[0] - playerX, actor.tesPos[1] - playerY);
        // OpenMW combat.cpp:79-81 @ f4bec41: a knocked-down blocker cannot block.
        boolean playerKnockedDown = playerEffectStats != null && playerEffectStats.getKnockedDown();
        CombatRules.Strike strike = CombatRules.resolve(raw, att, playerFighter, false,
            CombatRules.blockAngleOk(angle) && !playerKnockedDown, false, playerKnockedDown,
            combatRng.nextInt(100), combatRng.nextInt(100), DebugVars.balancedCombat);
        actor.vitals.fatigue = Math.max(0f, actor.vitals.fatigue - (float) strike.fatigueCost);
        // OpenMW npc.cpp:635/655 @ f4bec41: weapon wear from the post-adjust damage, hit or miss.
        if (!actor.creature && actor.weaponObj != null) {
            wearActorWeapon(actor, actor.weaponObj, raw, strike.hit);
        }
        // Damage after normal-weapon resistance, for shield and armor wear.
        boolean normalWeapon = CombatRules.isNormalWeapon(att.hasWeapon, att.weaponFlags, att.weaponEnchanted);
        double resisted = CombatRules.resistNormalWeaponDamage(raw, normalWeapon,
            playerFighter.resistNormalWeapons, playerFighter.weaknessToNormalWeapons);
        if (playerKnockedDown) {
            resisted *= CombatRules.KO_DAMAGE_MULT;
        }
        pendingPlayerDamage += (float) strike.damage;
        // Hit-attempt record for forced flee (aicombat.cpp:40-44,199-201
        // @ f4bec41): this actor's swing resolved on the player.
        // Upstream presets the record at combat start on crime/guard
        // paths; Java records the exchange here (see forcedFleeEntry).
        actor.hitAttemptOnPlayer = true;
        pendingPlayerKnockdownStrikes.add(new float[]{(float) strike.damage, (float) strike.blockFatigueCost});
        pendingBlockFatigue += (float) strike.blockFatigueCost;
        // combat.cpp:516, 522 @ f4bec41: bare-hand hit sounds at the victim (the player here).
        if (strike.hit && !strike.blocked && !actor.creature && actor.weaponObj == null) {
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.HIT, true,
                actor.stats != null && actor.stats.isWerewolf(),
                effectAggregate(playerEffects, MagicRules.EFFECT_PARALYZE) > 0 || playerKnockedDown, null,
                playerX, playerY, playerZ, 1f, 1f);
        }
        if (strike.hit) {
            // disease.hpp:26-86 @ f4bec41: contact rolls on any landed
            // swing, blocked or not (npc.cpp:705 placement).
            diseaseContactPlayer(actor);
        }
        if (strike.blocked) {
            // OpenMW combat.cpp:172-173 @ f4bec41: a player block advances Block.
            pendingBlockHits++;
            // OpenMW combat.cpp:150-156 @ f4bec41: the blocking shield wears.
            wearPlayerShield(resisted);
            // combat.cpp:141-148 @ f4bec41: shield-class hit at the blocker (the player here).
            ItemUnit playerShield = playerWornUnits.get(EquipRules.SLOT_CARRIED_LEFT);
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.BLOCK, false, false, false,
                playerShield != null ? playerShield.obj : null, playerX, playerY, playerZ, 1f, 1f);
        }
        if (strike.hit && !strike.blocked && strike.damage > 0) {
            // OpenMW combat/local.lua:178-188 @ f4bec41: armor hit advances armor skill.
            pendingArmorHits++;
            // OpenMW combat/local.lua:182-192 @ f4bec41: picked armor piece wears.
            if (GearWearRules.armorWearApplies(actor.creature, actor.weaponObj != null, false)) {
                wearPlayerArmor(resisted, CombatRules.adjustDamageForArmor(resisted, playerFighter.armorRating));
            }
        }
        if (strike.hit && !strike.blocked && strike.damage > 0) {
            // OpenMW combat.cpp:346-408 @ f4bec41: the player's elemental shields burn the attacker.
            burnAttackerWithShields(actor, att, playerEffects, true);
            if (!actor.vitals.dead()) {
                // OpenMW combat.cpp:49-69 @ f4bec41: on-strike enchantment fires.
                applyWeaponEnchantLines(actor, playerEffects, playerTarget(false), actor.weaponObj, att, false);
            }
        }
    }

    /**
     * Melee swing landing on a non-player combat target: the
     * {@link #actorStrike} resolve with the defender snapshot in the
     * player's place (combat.cpp:209-222, 346-408 @ f4bec41). No crime
     * and no player skill or disease side effects; a landed hit
     * retaliates through {@link #noteAttacker}.
     */
    private void actorStrikeActor(NpcActor actor, NpcActor target) {
        if (actor == null || target == null || target.dead || target.vitals.dead()) {
            return;
        }
        if (actor.weaponObj != null) {
            actor.drawState = CombatRules.DRAW_WEAPON;
        }
        CombatRules.Fighter att = attackerFighter(actor);
        int attackType = actor.swing != null ? actor.swingAttackType
            : !actor.creature && actor.weaponObj != null
                ? CombatRules.chooseBestAttack(actor.weaponObj, combatRng.nextFloat())
                : combatRng.nextInt(3);
        if (actor.swing == null) {
            playAttackAnim(actor, attackType);
        }
        double draw = actor.sampledStrength;
        if (actor.swing == null) {
            playSwingSwish(actor, draw);
        }
        double raw;
        boolean targetParalyzed = effectAggregate(target.effects, MagicRules.EFFECT_PARALYZE) > 0;
        boolean targetKnockedDown = target.stats != null && target.stats.getKnockedDown();
        if (actor.creature) {
            raw = CombatRules.creatureDamage(actor.creaRecord, attackType, draw, att.strength);
        } else if (actor.weaponObj != null) {
            ItemUnit weaponUnit = unitFor(actor, actor.weaponObj);
            double normalized = weaponUnit != null
                ? unitHealthNormalized(actor.weaponObj, weaponUnit)
                : CombatRules.itemHealthNormalized(actor.weaponObj, instanceFor(actor, actor.weaponObj));
            raw = CombatRules.weaponDamage(actor.weaponObj, attackType, draw, att.strength, normalized);
        } else {
            boolean attackerWerewolf = actor.stats != null && actor.stats.isWerewolf();
            raw = CombatRules.handToHandDamage(att.skill, att.strength, draw,
                targetParalyzed, targetKnockedDown, attackerWerewolf, 2, 1.0);
        }
        if (!actor.creature && target.vitals != null) {
            raw = CombatRules.applyWerewolfSilverMult((float) raw, att.weaponFlags,
                !target.creature && target.stats != null && target.stats.isWerewolf());
        }
        CombatRules.Fighter defender = snapshot(target);
        double angle = attackAngleDeg(Math.sin(target.yaw), Math.cos(target.yaw),
            actor.tesPos[0] - target.tesPos[0], actor.tesPos[1] - target.tesPos[1]);
        boolean hitUnaware = targetParalyzed || targetKnockedDown;
        CombatRules.Strike strike = CombatRules.resolve(raw, att, defender, hitUnaware,
            CombatRules.blockAngleOk(angle) && !targetKnockedDown, false, targetKnockedDown,
            combatRng.nextInt(100), combatRng.nextInt(100), DebugVars.balancedCombat);
        actor.vitals.fatigue = Math.max(0f, actor.vitals.fatigue - (float) strike.fatigueCost);
        if (!actor.creature && actor.weaponObj != null) {
            wearActorWeapon(actor, actor.weaponObj, raw, strike.hit);
        }
        boolean normalWeapon = CombatRules.isNormalWeapon(att.hasWeapon, att.weaponFlags, att.weaponEnchanted);
        double resisted = CombatRules.resistNormalWeaponDamage(raw, normalWeapon,
            defender.resistNormalWeapons, defender.weaknessToNormalWeapons);
        if (targetKnockedDown) {
            resisted *= CombatRules.KO_DAMAGE_MULT;
        }
        if (strike.blocked) {
            wearActorShield(target, resisted);
            // combat.cpp:141-148 @ f4bec41: shield-class hit at the blocker.
            ItemUnit targetShield = target.armorBySlot == null ? null
                : target.armorBySlot.get(EquipRules.SLOT_CARRIED_LEFT);
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.BLOCK, false, false, false,
                targetShield != null && target.hasShield ? targetShield.obj : null,
                target.tesPos[0], target.tesPos[1], target.tesPos[2], 1f, 1f);
        } else if (strike.hit && strike.damage > 0
                // combat/local.lua:190-193 @ f4bec41: unarmed creature
                // attacks do not wear the victim's armor (default).
                && GearWearRules.armorWearApplies(actor.creature, actor.weaponObj != null, false)) {
            wearActorArmor(target, resisted, CombatRules.adjustDamageForArmor(resisted, defender.armorRating));
        }
        target.vitals.fatigue = Math.max(0f, target.vitals.fatigue - (float) strike.fatigueCost);
        if (strike.blockFatigueCost > 0) {
            target.vitals.fatigue = Math.max(0f, target.vitals.fatigue - (float) strike.blockFatigueCost);
        }
        // combat.cpp:516, 522 @ f4bec41: bare-hand hit sounds at the victim.
        if (strike.hit && !strike.blocked && !actor.creature && actor.weaponObj == null) {
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.HIT, true,
                actor.stats != null && actor.stats.isWerewolf(), hitUnaware, null,
                target.tesPos[0], target.tesPos[1], target.tesPos[2], 1f, 1f);
        }
        if (strike.hit) {
            if (strike.damage > 0) {
                target.vitals.damage((float) strike.damage);
            }
            noteAttacker(target, actor);
            if (target.vitals.dead()) {
                kill(target);
            } else {
                // KNOCKDOWN: damage roll + fatigue knockout after the
                // pools above moved (npc.cpp:813-822,
                // creature.cpp:444-452 @ f4bec41).
                maybeKnockDownActor(target, (float) strike.damage,
                    strike.fatigueCost + strike.blockFatigueCost > 0, combatRng);
                if (strike.damage > 0
                        && (target.stats == null || !target.stats.getKnockedDown())) {
                    playHitAnim(target);
                }
            }
            if (!strike.blocked && strike.damage > 0) {
                burnAttackerWithShields(actor, att, target.effects, false);
                if (!actor.vitals.dead()) {
                    applyWeaponEnchantLines(actor, target.effects, actorTarget(target),
                        actor.weaponObj, att, false);
                }
            }
        }
    }

    /** Elemental shield effect ids in OpenMW order (combat.cpp:353-354 @ f4bec41). */
    private static final int[] SHIELD_EFFECTS = {
        MagicRules.EFFECT_FIRE_SHIELD, MagicRules.EFFECT_LIGHTNING_SHIELD, MagicRules.EFFECT_FROST_SHIELD,
    };

    /** Whether this actor's front package follows or escorts the player. */
    private static boolean isPlayerFollower(NpcActor actor) {
        if (actor.packages.isEmpty()) {
            return false;
        }
        AiPackage front = actor.packages.get(0);
        return (front.kind == AiPackage.Kind.FOLLOW || front.kind == AiPackage.Kind.ESCORT)
            && front.targetId != null && front.targetId.equalsIgnoreCase("player");
    }

    /** Whether the actor behind this placed node is paralyzed (hand-to-hand health damage check). */
    public boolean targetParalyzed(SceneNode placed) {
        NpcActor actor = byPlaced(placed);
        return actor != null && effectAggregate(actor.effects, MagicRules.EFFECT_PARALYZE) > 0;
    }

    public boolean targetKnockedDown(SceneNode placed) {
        NpcActor actor = byPlaced(placed);
        return actor != null && actor.stats != null && actor.stats.getKnockedDown();
    }

    // KNOCKDOWN: live GMSTs for the damage roll, pushed by the app like
    // movementGmsts (setMovementGmsts); VANILLA until then. The roll
    // reads npc.cpp:814-818 / creature.cpp:445-449 @ f4bec41 values
    // fKnockDownMult, iKnockDownOddsMult, iKnockDownOddsBase.
    private KnockdownRules.Gmsts knockdownGmsts = KnockdownRules.Gmsts.VANILLA;

    public void setKnockdownGmsts(KnockdownRules.Gmsts gmsts) {
        knockdownGmsts = gmsts == null ? KnockdownRules.Gmsts.VANILLA : gmsts;
    }

    /**
     * KNOCKDOWN decision after a landed strike on this actor: health
     * damage roll (npc.cpp:813-820, creature.cpp:444-452 @ f4bec41)
     * and, when this strike drained the victim's fatigue, the fatigue
     * knockout (character.cpp:392,436-439 @ f4bec41; knockout wins the
     * pose, character.cpp:436-443). On a trigger the ActorStats timer
     * stand-in starts (upstream ends the state with the animation,
     * character.cpp:412-424 @ f4bec41) and the fall pose plays once
     * per episode. The roll is spent only when the damage clears the
     * agility gate, so non-qualifying hits keep the rng sequence.
     * {@code rng} is the strike's own roll stream.
     */
    private void maybeKnockDownActor(NpcActor actor, float healthDamage, boolean fatigueDrained, Random rng) {
        if (actor == null || actor.dead || actor.stats == null || actor.vitals == null
                || actor.vitals.dead()) {
            return;
        }
        boolean knockedOut = fatigueDrained
            && KnockdownRules.isKnockedOut(actor.vitals.fatigue, actor.vitals.baseFatigue);
        boolean knockedDown = false;
        if (!knockedOut && healthDamage >= 0.001f) {
            float agility = actor.stats.modifiedAttribute(CombatRules.ATTRIBUTE_AGILITY);
            if (KnockdownRules.agilityTerm(knockdownGmsts, agility) <= healthDamage) {
                knockedDown = KnockdownRules.knockDownFromDamage(knockdownGmsts, agility,
                    healthDamage, true, rng.nextInt(100));
            }
        }
        if (!knockedOut && !knockedDown) {
            return;
        }
        if (!actor.stats.getKnockedDown()) {
            actor.knockdownPose = false; // new episode: the fall pose may play again
        }
        actor.stats.setKnockedDown(KnockdownRules.knockdownDurationSeconds());
        playKnockdownPose(actor, knockedOut);
    }

    /**
     * KNOCKOUT loop gate (character.cpp:392,425-426 @ f4bec41): the
     * knockout clip loops while the fatigue predicate holds
     * (upstream {@code current < 0 || base == 0}; Java pools clamp at
     * zero, so {@link KnockdownRules#isKnockedOut} reads {@code <= 0}).
     * Java restarts the pose on finish instead of enabling looping
     * mid-clip. Remainder: upstream the state itself ends with the
     * animation or fatigue recovery (character.cpp:412-427 @ f4bec41);
     * the Java stand-in timer still ends the episode after
     * {@link KnockdownRules#knockdownDurationSeconds()} even at zero
     * fatigue, and a damage knockdown with fatigue above zero never
     * loops. {@code poseFinished} is the caller's one-shot end check.
     */
    static boolean shouldRestartKnockoutPose(boolean poseFinished, float fatigueCurrent,
                                             float fatigueBase) {
        return poseFinished && KnockdownRules.isKnockedOut(fatigueCurrent, fatigueBase);
    }

    /**
     * KNOCKDOWN fall clip, once per down episode, restarted by the
     * update loop while knockout holds (hitStateToAnimGroup,
     * character.cpp:227-237 @ f4bec41: swimknockdown/knockdown,
     * swimknockout/knockout). A missing clip leaves the actor frozen
     * standing for the timer: movement and attacks still stop in
     * update, only the pose is missing.
     */
    private void playKnockdownPose(NpcActor actor, boolean knockedOut) {
        if (actor.knockdownPose) {
            return;
        }
        actor.knockdownPose = true;
        boolean swimming = actorSwimmingForAnim(actor);
        String[] groups = knockedOut
            ? new String[]{swimming ? "swimknockout" : "knockout", swimming ? "knockout" : "swimknockout"}
            : new String[]{swimming ? "swimknockdown" : "knockdown",
                swimming ? "knockdown" : "swimknockdown"};
        for (String group : groups) {
            if (playOneShot(actor, group)) {
                actor.specialIdle = true;
                actor.hitClip = true;
                return;
            }
        }
    }

    /** Live fatigue term for the NPC behind this record id, for barter pricing; full when not found. */
    public float npcFatigueTerm(String recordId) {
        if (recordId != null) {
            for (NpcActor actor : actors) {
                if (!actor.creature && actor.npcRecord != null
                    && recordId.equalsIgnoreCase(actor.npcRecord.id)) {
                    return (float) CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
                }
            }
        }
        return (float) CombatRules.FATIGUE_BASE;
    }

    /**
     * Bow or crossbow clip for one actor: the draw segment on begin, the
     * follow-through on release. Missing groups or keys leave the pose
     * alone. Returns true when a segment played.
     */
    private boolean playRangedAnim(NpcActor actor, EsmObject weapon, boolean release) {
        if (actor == null || weapon == null) {
            return false;
        }
        String group = CombatRules.weaponAnimGroup(weapon.weaponType);
        boolean ok;
        if (release) {
            ok = playGroup(actor, group, "shoot release", "shoot follow stop", false, true);
        } else {
            ok = playGroup(actor, group, "shoot start", "shoot release", false, true)
                || playGroup(actor, group, "shoot start", "shoot max attack", false, true)
                || playGroup(actor, group, "start", "stop", false, false);
        }
        if (ok) {
            actor.specialIdle = true;
        }
        return ok;
    }

    /**
     * Held aimed pose between shots: plays the last part of the draw-in
     * once, then loops at full draw until the stance ends.
     */
    private boolean playBowHold(NpcActor actor, EsmObject weapon) {
        String group = CombatRules.weaponAnimGroup(weapon.weaponType);
        return playGroupInternal(actor, group, "shoot min attack", "shoot release", false, true, true)
            || playGroupInternal(actor, group, "shoot start", "shoot release", false, true, true);
    }

    /**
     * Start a timed melee swing at the combat decision point
     * (aicombat.cpp:645-684 @ f4bec41 startAttackIfReady): roll the
     * attack type and strength target, charge the cooldown, and play
     * the wind-up segment ({@code <type> start} to
     * {@code <type> max attack}, character.cpp:1704-1718 @ f4bec41).
     * Creatures play their whole attack1-3 clip (random animations
     * never wind up). A swing whose clips or hit key are missing
     * resolves at once through {@link #legacySwingHit}.
     */
    private void startMeleeSwing(NpcActor actor) {
        if (actor.weaponObj != null) {
            actor.drawState = CombatRules.DRAW_WEAPON;
        }
        int attackType = !actor.creature && actor.weaponObj != null
            ? CombatRules.chooseBestAttack(actor.weaponObj, combatRng.nextFloat())
            : combatRng.nextInt(3);
        actor.strengthTarget = combatRng.nextFloat();
        float fallbackRoll = combatRng.nextFloat();
        String type = CombatRules.attackTypeName(attackType);
        float minAttack = -1f;
        float maxAttack = -1f;
        float hitTime;
        String group;
        if (actor.creature) {
            if (!playAttackAnim(actor, attackType) || actor.idle == null) {
                legacySwingHit(actor);
                return;
            }
            group = actor.idle.group;
            hitTime = swingTextKeyTime(actor.kf, group, "hit");
        } else {
            String weaponGroup = actor.weaponObj != null
                ? CombatRules.weaponAnimGroup(actor.weaponObj.weaponType) : "handtohand";
            if (playWindUpSegment(actor, weaponGroup, type)) {
                group = weaponGroup;
            } else if (!"handtohand".equals(weaponGroup)
                    && playWindUpSegment(actor, "handtohand", type)) {
                group = "handtohand";
            } else {
                legacySwingHit(actor);
                return;
            }
            minAttack = swingTextKeyTime(actor.kf, group, type + " min attack");
            maxAttack = swingTextKeyTime(actor.kf, group, type + " max attack");
            hitTime = swingTextKeyTime(actor.kf, group, type + " hit");
            if (maxAttack < 0f || !(maxAttack < hitTime)) {
                legacySwingHit(actor);
                return;
            }
            actor.specialIdle = true;
        }
        actor.swing = new SwingTimingRules();
        actor.swingAttackType = attackType;
        actor.swingGroup = group;
        actor.swingWeapon = actor.weaponObj;
        actor.swingMinAttack = minAttack;
        actor.swingMaxAttack = maxAttack;
        actor.swingHitTime = hitTime;
        actor.swingFallbackRoll = fallbackRoll;
        actor.swingAnimSpeed = !actor.creature && actor.weaponObj != null
            && actor.weaponObj.weaponSpeed > 0f ? actor.weaponObj.weaponSpeed : 1f;
        actor.attackCooldownLeft = (float) actorCooldown(actor);
        updatePendingSwing(actor);
    }

    /** Immediate strike for a swing with no usable wind-up or hit key; the pre-timing behavior. */
    private void legacySwingHit(NpcActor actor) {
        sampleAttackStrength(actor);
        NpcActor foe = actor.combatTarget;
        boolean foeIsPlayer = foe == null || foe.dead || foe.vitals.dead();
        if (foeIsPlayer) {
            actorStrike(actor);
        } else {
            actorStrikeActor(actor, foe);
        }
        actor.attackCooldownLeft = (float) actorCooldown(actor);
    }

    /**
     * Tick the live swing once per combat frame (aicombat.cpp:686-695
     * updateAttack hold, character.cpp:1725-1755 release,
     * :1088-1112 hit key @ f4bec41). The NPC hold verdict samples the
     * wind-up clip clock against the rolled target; release plays
     * the release segment and the swish, the hit key resolves the
     * strike exactly once, and the follow segment ends the swing.
     * A replaced clip, a flinch, a weapon swap, or lost combat
     * cancels the swing with no strike.
     */
    private void updatePendingSwing(NpcActor actor) {
        SwingTimingRules swing = actor.swing;
        if (swing == null) {
            return;
        }
        if (actor.dead || !actorInCombat(actor) || hitPoseLocked(actor) || actor.idle == null
                || actor.swingGroup == null || !actor.swingGroup.equalsIgnoreCase(actor.idle.group)
                || actor.weaponObj != actor.swingWeapon) {
            clearPendingSwing(actor);
            return;
        }
        boolean randomAnim = actor.creature;
        float animTime = actor.idle.time;
        boolean held = randomAnim || SwingTimingRules.npcHold(false, animTime,
            actor.swingMinAttack, actor.swingMaxAttack, true, actor.strengthTarget);
        SwingTimingRules.Phase phaseBefore = swing.phase();
        boolean hitKeyReached = actor.swingHitTime < 0f || animTime >= actor.swingHitTime;
        boolean followReady = phaseBefore == SwingTimingRules.Phase.RELEASE
            && actor.swingHitTime >= 0f && animTime >= actor.swingHitTime;
        boolean followFinished = phaseBefore == SwingTimingRules.Phase.FOLLOW
            && idleFinished(actor);
        SwingTimingRules.Step step = swing.tick(new SwingTimingRules.Input(held, true, false,
            randomAnim, animTime, actor.swingMinAttack, actor.swingMaxAttack,
            actor.swingFallbackRoll, hitKeyReached, followReady, followFinished));
        String type = CombatRules.attackTypeName(actor.swingAttackType);
        if (step.released()) {
            actor.sampledStrength = step.strength();
            if (!randomAnim) {
                playReleaseSegment(actor, actor.swingGroup, type, step.strength());
            }
            playSwingSwish(actor, step.strength());
        }
        if (step.hitMoment()) {
            NpcActor foe = actor.combatTarget;
            boolean foeIsPlayer = foe == null || foe.dead || foe.vitals.dead();
            if (foeIsPlayer) {
                actorStrike(actor);
            } else {
                actorStrikeActor(actor, foe);
            }
        }
        if (step.followStarted() && !randomAnim) {
            playFollowSegment(actor, actor.swingGroup, type, actor.sampledStrength);
        }
        if (step.finished()) {
            clearPendingSwing(actor);
        }
    }

    /** Drop the live swing without a strike; the sampled strength stays on the actor. */
    private static void clearPendingSwing(NpcActor actor) {
        if (actor.swing != null) {
            actor.swing.cancel();
        }
        actor.swing = null;
        actor.swingGroup = null;
        actor.swingWeapon = null;
        actor.swingAnimSpeed = 0f;
        actor.swingMinAttack = -1f;
        actor.swingMaxAttack = -1f;
        actor.swingHitTime = -1f;
    }

    /** Wind-up segment: {@code <type> start} to {@code <type> max attack} (character.cpp:1704-1718 @ f4bec41). */
    private boolean playWindUpSegment(NpcActor actor, String group, String type) {
        setHeldStance(actor, false);
        return playGroup(actor, group, type + " start", type + " max attack", false, true);
    }

    /**
     * Release segment: {@code <type> max attack} to {@code <type> hit},
     * entered part-way by strength (character.cpp:1761-1787 @ f4bec41).
     */
    private boolean playReleaseSegment(NpcActor actor, String group, String type, float strength) {
        boolean ok = playGroup(actor, group, type + " max attack", type + " hit", false, true);
        if (!ok || actor.idle == null) {
            return ok;
        }
        float minAttack = swingTextKeyTime(actor.kf, group, type + " min attack");
        float maxAttack = swingTextKeyTime(actor.kf, group, type + " max attack");
        float minHit = swingTextKeyTime(actor.kf, group, type + " min hit");
        float hit = swingTextKeyTime(actor.kf, group, type + " hit");
        float startPoint = SwingTimingRules.releaseStartPoint(strength, minAttack, maxAttack, minHit, hit);
        if (maxAttack >= 0f && hit > maxAttack) {
            float t = maxAttack + startPoint * (hit - maxAttack);
            if (t > actor.idle.time) {
                actor.idle.time = t;
            }
        }
        return ok;
    }

    /** Follow segment for the strength band (character.cpp:1792-1812 @ f4bec41), large then small as fallbacks. */
    private boolean playFollowSegment(NpcActor actor, String group, String type, float strength) {
        String band = SwingTimingRules.followBand(strength);
        if (playGroup(actor, group, type + " " + band + " follow start",
                type + " " + band + " follow stop", false, true)) {
            return true;
        }
        if (!"large".equals(band) && playGroup(actor, group, type + " large follow start",
                type + " large follow stop", false, true)) {
            return true;
        }
        return playGroup(actor, group, type + " small follow start",
            type + " small follow stop", false, true);
    }

    /** Time of {@code <group>: <event>} in a kf, or -1 (same exact match as {@link #actorTextKeyTime}). */
    private static float swingTextKeyTime(KfFile kf, String group, String event) {
        if (kf == null || group == null || event == null) {
            return -1f;
        }
        String want = group + ": " + event;
        for (KfFile.TextKey key : kf.textKeys) {
            if (want.equalsIgnoreCase(key.text)) {
                return key.time;
            }
        }
        return -1f;
    }

    /** Swing swish at the attacker (character.cpp:1259-1268 @ f4bec41 prepareHit). */
    private void playSwingSwish(NpcActor actor, double draw) {
        playPositionalCombatSound(actor.creature ? null : actor.weaponObj,
            io.github.jvmmw.esm.CombatSoundRules.Kind.SWING,
            !actor.creature && actor.weaponObj == null,
            !actor.creature && actor.stats != null && actor.stats.isWerewolf(), false, null,
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2],
            io.github.jvmmw.esm.CombatSoundRules.swingVolume(draw),
            io.github.jvmmw.esm.CombatSoundRules.swingPitch(draw));
    }

    /**
     * Swing clip for an actor strike, one shot. Creatures use attack1-3 by
     * attack type. People use their weapon group's segment for the rolled
     * attack type ({@code <type> start} to {@code <type> small follow stop};
     * the groups carry no plain start/stop keys), falling back to the
     * large follow stop, then to fists.
     */
    private boolean playAttackAnim(NpcActor actor, int attackType) {
        setHeldStance(actor, false);
        boolean ok;
        if (actor.creature) {
            ok = playOneShot(actor, "attack" + (attackType + 1))
                || playOneShot(actor, "attack1") || playOneShot(actor, "attack2")
                || playOneShot(actor, "attack3");
        } else {
            String group = actor.weaponObj != null
                ? CombatRules.weaponAnimGroup(actor.weaponObj.weaponType) : "handtohand";
            String type = CombatRules.attackTypeName(attackType);
            ok = playGroup(actor, group, type + " start", type + " small follow stop", false, true)
                || playGroup(actor, group, type + " start", type + " large follow stop", false, true)
                || playGroup(actor, group, "start", "stop", false, false);
            if (!ok && !"handtohand".equals(group)) {
                ok = playGroup(actor, "handtohand", type + " start", type + " small follow stop", false, true)
                    || playGroup(actor, "handtohand", type + " start", type + " large follow stop", false, true)
                    || playGroup(actor, "handtohand", "start", "stop", false, false);
            }
        }
        if (ok) {
            actor.specialIdle = true;
        }
        return ok;
    }

    /** Flinch clip when a landed hit damages this actor, one shot. */
    private void playHitAnim(NpcActor actor) {
        if (hitPoseLocked(actor)) {
            // Already flinching: restarting the clip on every landed hit
            // loops the fall/get-up cycle under sustained fire (spear
            // cadence, fast arrows). Let this flinch run out.
            return;
        }
        int count = actor.creature ? 3 : 5;
        int first = combatRng.nextInt(count);
        for (int i = 0; i < count; i++) {
            if (playOneShot(actor, "hit" + ((first + i) % count + 1))) {
                actor.specialIdle = true;
                actor.hitClip = true;
                return;
            }
        }
    }

    /** Death clip for any killed actor, one shot; the corpse then stays in the cell. */
    private boolean playDeathAnim(NpcActor actor) {
        int first = combatRng.nextInt(5);
        for (int i = 0; i < 5; i++) {
            if (playOneShot(actor, "death" + ((first + i) % 5 + 1))) {
                actor.specialIdle = true;
                return true;
            }
        }
        return false;
    }

    private boolean playOneShot(NpcActor actor, String group) {
        return playGroup(actor, group, "start", "stop", false, false);
    }

    /**
     * Player melee critical-strike gate (npc.cpp:677-687 @ f4bec41):
     * the hit roll succeeded and the victim is unaware. Blocked hits
     * still count: upstream plays the sound before blockMeleeAttack
     * (npc.cpp:699) zeroes the damage. The audible result still
     * rides the healthdmg gate in CombatSoundRules.
     */
    static boolean isCriticalStrike(boolean hit, boolean unaware) {
        return hit && unaware;
    }

    /**
     * Upstream healthdmg for the melee crit sound (npc.cpp:683-687;
     * combat.cpp:482, 497-499 @ f4bec41): weapon hits always count;
     * bare hands count only on a paralyzed or knocked-down victim,
     * or from a werewolf attacker.
     */
    static boolean criticalHealthDamage(boolean hasWeapon, boolean paralyzed, boolean knockedDown,
                                         boolean attackerWerewolf) {
        return hasWeapon || paralyzed || knockedDown || attackerWerewolf;
    }

    /**
     * Player ranged critical-strike gate (combat.cpp:277-288 @
     * f4bec41): the shot landed, the victim is unaware, and the
     * victim is not knocked down (a knocked-down victim takes the
     * KO multiplier silently).
     */
    static boolean isRangedCriticalStrike(boolean hit, boolean unaware, boolean knockedDown) {
        return hit && unaware && !knockedDown;
    }

    /**
     * The player's swing landing on one actor, resolved here where the defender
     * snapshot lives. Damage, fatigue, hostility, and death apply at once.
     * Returns null when the target is gone or already dead.
     */
    public CombatRules.Strike playerStrike(SceneNode targetPlaced, CombatRules.Fighter attacker,
                                           double raw, Random rng) {
        NpcActor actor = byPlaced(targetPlaced);
        if (actor == null || actor.dead) {
            return null;
        }
        // OpenMW npc.cpp:675-689 @ f4bec41: an unaware victim takes the
        // critical strike multiplier; combat.cpp:323-328: unaware, down,
        // or paralyzed victims also lose evasion in the hit roll.
        boolean knockedDown = actor.stats != null && actor.stats.getKnockedDown();
        boolean paralyzed = effectAggregate(actor.effects, MagicRules.EFFECT_PARALYZE) > 0;
        boolean unaware = !actor.hostile && !awarenessOfPlayer(actor, true);
        if (unaware) {
            raw *= CombatRules.COMBAT_CRITICAL_STRIKE_MULT;
        }
        boolean hitUnaware = unaware || knockedDown || paralyzed;
        CombatRules.Fighter defender = snapshot(actor);
        double angle = attackAngleDeg(Math.sin(actor.yaw), Math.cos(actor.yaw),
            playerX - actor.tesPos[0], playerY - actor.tesPos[1]);
        // OpenMW combat.cpp:79-81 @ f4bec41: a knocked-down blocker cannot block.
        CombatRules.Strike strike = CombatRules.resolve(raw, attacker, defender, hitUnaware,
            CombatRules.blockAngleOk(angle) && !knockedDown,
            false, knockedDown,
            rng.nextInt(100), rng.nextInt(100), DebugVars.balancedCombat);
        // Damage after resistance and multipliers, for shield and armor wear.
        boolean normalWeapon = CombatRules.isNormalWeapon(attacker.hasWeapon, attacker.weaponFlags,
            attacker.weaponEnchanted);
        double resisted = CombatRules.resistNormalWeaponDamage(raw, normalWeapon,
            defender.resistNormalWeapons, defender.weaknessToNormalWeapons);
        if (knockedDown) {
            resisted *= CombatRules.KO_DAMAGE_MULT;
        }
        // npc.cpp:683-687 @ f4bec41: critical damage sound at the victim,
        // played before the block check below zeroes the damage (npc.cpp:699).
        if (isCriticalStrike(strike.hit, unaware)) {
            boolean bareHands = attacker == null || !attacker.hasWeapon;
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.CRITICAL,
                bareHands, playerWerewolf,
                criticalHealthDamage(!bareHands, paralyzed, knockedDown, playerWerewolf), null,
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], 1f, 1f);
        }
        if (strike.blocked) {
            // OpenMW combat.cpp:150-156 @ f4bec41: the blocking shield wears.
            wearActorShield(actor, resisted);
            // combat.cpp:141-148 @ f4bec41: shield-class hit at the blocker.
            ItemUnit actorShield = actor.armorBySlot == null ? null
                : actor.armorBySlot.get(EquipRules.SLOT_CARRIED_LEFT);
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.BLOCK, false, false, false,
                actorShield != null && actor.hasShield ? actorShield.obj : null,
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], 1f, 1f);
        } else if (strike.hit && strike.damage > 0) {
            // OpenMW combat/local.lua:182-192 @ f4bec41: picked armor piece wears.
            wearActorArmor(actor, resisted, CombatRules.adjustDamageForArmor(resisted, defender.armorRating));
        }
        actor.vitals.fatigue = Math.max(0f, actor.vitals.fatigue - (float) strike.fatigueCost);
        if (strike.blockFatigueCost > 0) {
            actor.vitals.fatigue = Math.max(0f,
                actor.vitals.fatigue - (float) strike.blockFatigueCost);
        }
        if (strike.hit) {
            // OpenMW combat.cpp:712-733 @ f4bec41 (friendlyHit): a follower
            // absorbs the first hits without damage or hostility; the fourth
            // hit lands normally. The complain line is not spoken (no hook).
            if (!actor.creature && !actor.hostile && isPlayerFollower(actor)) {
                actor.friendlyHits++;
                if (actor.friendlyHits < 4) {
                    return strike;
                }
            }
            boolean wasHostile = actor.hostile;
            if (strike.damage > 0) {
                actor.vitals.damage((float) strike.damage);
            }
            actor.playerStruckMe = true;
            if (!actor.creature) {
                actor.hostile = true;
            }
            refreshCombatTarget(actor);
            // Assault/murder crime (actorAttacked/actorKilled): after
            // the friendlyHit absorb above, with the pre-hit hostile
            // snapshot (npc.cpp:720-728 @ f4bec41 order).
            fireCrimeHit(actor, wasHostile);
            if (actor.vitals.dead()) {
                kill(actor);
            } else {
                // KNOCKDOWN: damage roll + fatigue knockout after the
                // pools above moved (npc.cpp:813-822 @ f4bec41).
                maybeKnockDownActor(actor, (float) strike.damage,
                    strike.fatigueCost + strike.blockFatigueCost > 0, rng);
                if (strike.damage > 0
                        && (actor.stats == null || !actor.stats.getKnockedDown())) {
                    playHitAnim(actor);
                }
            }
            if (!strike.blocked && strike.damage > 0 && playerFighter != null && attacker != null) {
                // OpenMW combat.cpp:346-408 @ f4bec41: the victim's elemental
                // shields burn the player-attacker for each shield up.
                for (int shieldId : SHIELD_EFFECTS) {
                    float magnitude = effectAggregate(actor.effects, shieldId);
                    if (magnitude <= 0) {
                        continue;
                    }
                    // combat.cpp:396-399 @ f4bec41: swapped scaleDamage
                    // (shield owner is the NPC victim, player takes it).
                    double burn = CombatRules.elementalShieldDamageScaled(magnitude,
                        attacker.destructionSkill, attacker.willpower, attacker.luck,
                        attacker.fatigueCurrent, attacker.fatigueMax, 0.0, rng.nextInt(100),
                        false, false, true, difficultySetting(),
                        io.github.jvmmw.actor.DifficultyScaling.DIFFICULTY_MULT);
                    pendingPlayerDamage += (float) CombatRules.reduceByArmor(burn, playerFighter.armorRating);
                }
            }
        }
        return strike;
    }

    /**
     * An arrow landing on one actor, resolved here where the defender
     * snapshot lives. Mirrors {@link #playerStrike} through the no-block
     * ranged resolve, except no fatigue moves at impact: the player paid
     * at release. Player shots set hostility and queue a result for the
     * app log; an NPC shot striking a third party leaves hostility alone.
     * Returns null when the target is gone or already dead.
     */
    public CombatRules.Strike rangedStrike(SceneNode targetPlaced, CombatRules.Fighter attacker,
                                           double raw, Random rng, boolean byPlayer) {
        return rangedStrike(targetPlaced, attacker, raw, rng, byPlayer, null, null, null);
    }

    public CombatRules.Strike rangedStrike(SceneNode targetPlaced, CombatRules.Fighter attacker,
                                           double raw, Random rng, boolean byPlayer,
                                           EsmObject ammo, SceneNode shooterPlaced, EsmObject projectile) {
        NpcActor actor = byPlaced(targetPlaced);
        if (actor == null || actor.dead) {
            if (byPlayer) {
                noteShotResult(targetPlaced, false, 0f);
            }
            return null;
        }
        // OpenMW combat.cpp:277-288 @ f4bec41: unaware or knocked-down
        // victims take the knockout multiplier on arrow hits.
        boolean knockedDown = actor.stats != null && actor.stats.getKnockedDown();
        boolean paralyzed = effectAggregate(actor.effects, MagicRules.EFFECT_PARALYZE) > 0;
        boolean unaware = byPlayer && !actor.hostile && !awarenessOfPlayer(actor, true);
        boolean hitUnaware = unaware || knockedDown || paralyzed;
        boolean knockout = unaware || knockedDown;
        CombatRules.Fighter defender = snapshot(actor);
        // OpenMW combat.cpp:269-272 @ f4bec41 (projectileHit): normal
        // resistance reads the projectile record when the weapon is
        // its own projectile (thrown: no ammo), the only-appropriate
        // setting is on (absent here, vanilla false), or the launcher
        // is a normal weapon.
        boolean launcherNormal = CombatRules.isNormalWeapon(attacker.hasWeapon, attacker.weaponFlags,
            attacker.weaponEnchanted);
        boolean weaponIsProjectile = ammo == null && projectile != null;
        boolean resistApplies = CombatRules.projectileResistNormalApplies(weaponIsProjectile, false, launcherNormal);
        EsmObject projectileRecord = ammo != null ? ammo : projectile;
        boolean projectileNormal = resistApplies && projectileRecord != null
            && CombatRules.isNormalWeapon(true, projectileRecord.weaponFlags,
                projectileRecord.enchantId != null && !projectileRecord.enchantId.isEmpty());
        CombatRules.Strike strike = CombatRules.resolveRanged(raw, attacker, defender, hitUnaware, knockout,
            rng.nextInt(100), DebugVars.balancedCombat, projectileNormal,
            projectileRecord != null ? projectileRecord.weaponFlags : 0,
            !actor.creature && actor.stats != null && actor.stats.isWerewolf());
        // combat.cpp:281-288 @ f4bec41: unaware (not knocked-down) victim
        // takes the critical damage sound; healthDamage=true carries the
        // resolver gate only (upstream ranged has no healthdmg term).
        if (isRangedCriticalStrike(strike.hit, unaware, knockedDown)) {
            playPositionalCombatSound(null, io.github.jvmmw.esm.CombatSoundRules.Kind.CRITICAL, false, false,
                true, null, actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], 1f, 1f);
        }
        // OpenMW combat.cpp:248/265 @ f4bec41: bow wear from the post-adjust damage.
        NpcActor shooterActor = shooterPlaced == null ? null : byPlaced(shooterPlaced);
        if (shooterActor != null && shooterActor != actor && !shooterActor.dead
            && shooterActor.rangedWeaponObj != null) {
            wearActorWeapon(shooterActor, shooterActor.rangedWeaponObj, raw, strike.hit);
        } else if (byPlayer && projectile != null) {
            wearPlayerWeapon(projectile, raw, strike.hit);
        }
        if (strike.hit && strike.damage > 0) {
            boolean normalWeapon = projectileNormal;
            double resisted = CombatRules.resistNormalWeaponDamage(raw, normalWeapon,
                defender.resistNormalWeapons, defender.weaknessToNormalWeapons);
            if (knockout) {
                resisted *= CombatRules.KO_DAMAGE_MULT;
            }
            // OpenMW combat/local.lua:182-192 @ f4bec41: picked armor piece wears.
            wearActorArmor(actor, resisted, CombatRules.adjustDamageForArmor(resisted, defender.armorRating));
        }
        if (strike.hit) {
            boolean wasHostile = actor.hostile;
            if (strike.damage > 0) {
                actor.vitals.damage((float) strike.damage);
            }
            if (byPlayer && !actor.creature) {
                actor.hostile = true;
            }
            if (byPlayer) {
                actor.playerStruckMe = true;
                refreshCombatTarget(actor);
                fireCrimeHit(actor, wasHostile);
            } else if (shooterActor != null && shooterActor != actor && !shooterActor.dead) {
                // NPC arrow: the victim retaliates on the shooter, not the
                // player (actorAttacked, mechanicsmanagerimp.cpp:1531-1555
                // @ f4bec41).
                noteAttacker(actor, shooterActor);
            }
            if (strike.damage > 0) {
                if (shooterActor != null && shooterActor != actor && !shooterActor.dead) {
                    burnAttackerWithShields(shooterActor, attacker, actor.effects, false);
                }
                boolean appliedEnchantment = false;
                if (!byPlayer && shooterActor != null && !shooterActor.dead) {
                    // OpenMW combat.cpp:292 @ f4bec41: on-hit projectile enchantment
                    // (the projectile record, as in rangedHitPlayer below).
                    appliedEnchantment = applyWeaponEnchantLines(shooterActor, actor.effects,
                        actorTarget(actor), projectileRecord, attacker, true);
                } else if (byPlayer) {
                    // Player projectile enchantments fire after this strike in
                    // ProjectilePool.resolveActorHit, so the store gate reads
                    // the projectile record's WhenStrikes enchantment here
                    // (combat.cpp:292,296-302 @ f4bec41).
                    appliedEnchantment = projectileEnchantWouldApply(projectileRecord);
                }
                // OpenMW combat.cpp:296-302 @ f4bec41: a non-enchanted spent
                // projectile turns up in the (non-player) victim's inventory
                // at the store-chance roll, whoever fired it. This victim is
                // never the player (rangedHitPlayer owns that path), so the
                // stored unit joins the victim store and the corpse loot
                // projection (corpseContents). Exactly one unit per hit.
                int spentUnits = SpentProjectileRules.unitsToStore(false, strike.damage > 0,
                    appliedEnchantment, projectileRecord != null, combatRng.nextFloat());
                String spentId = SpentProjectileRules.storedRecordId(
                    projectileRecord != null ? projectileRecord.id : null, null);
                if (spentUnits > 0 && spentId != null && projectileRecord != null) {
                    // OpenMW containerstore.cpp:409-471 @ f4bec41 (add): the stuck arrow joins the victim store.
                    actor.store.add(new ItemUnit(spentId, projectileRecord, 1), spentUnits,
                        unit -> enchantMaxCharge(unit, currentCell));
                }
            }
            if (actor.vitals.dead()) {
                kill(actor);
            } else if (strike.damage > 0) {
                // KNOCKDOWN: damage roll only; a ranged hit drains no
                // victim fatigue here, so no knockout check
                // (npc.cpp:813-820 @ f4bec41).
                maybeKnockDownActor(actor, (float) strike.damage, false, rng);
                if (actor.stats == null || !actor.stats.getKnockedDown()) {
                    playHitAnim(actor);
                }
            }
        }
        if (byPlayer) {
            noteShotResult(targetPlaced, strike.hit, (float) strike.damage);
        }
        return strike;
    }

    /** NPC arrow arriving on the player. Damage rides the existing pending drain. */
    public CombatRules.Strike rangedHitPlayer(CombatRules.Fighter attacker, double raw, Random rng) {
        return rangedHitPlayer(attacker, raw, rng, null, null, null);
    }

    public CombatRules.Strike rangedHitPlayer(CombatRules.Fighter attacker, double raw, Random rng,
                                              SceneNode shooterPlaced, EsmObject ammo, EsmObject weapon) {
        if (playerFighter == null) {
            return null;
        }
        // OpenMW combat.cpp:269-272 @ f4bec41 (projectileHit): same
        // projectile-side verdict as rangedStrike.
        boolean launcherNormal = CombatRules.isNormalWeapon(attacker.hasWeapon, attacker.weaponFlags,
            attacker.weaponEnchanted);
        boolean weaponIsProjectile = ammo == null && weapon != null;
        boolean resistApplies = CombatRules.projectileResistNormalApplies(weaponIsProjectile, false, launcherNormal);
        EsmObject projectileRecord = ammo != null ? ammo : weapon;
        boolean projectileNormal = resistApplies && projectileRecord != null
            && CombatRules.isNormalWeapon(true, projectileRecord.weaponFlags,
                projectileRecord.enchantId != null && !projectileRecord.enchantId.isEmpty());
        CombatRules.Strike strike = CombatRules.resolveRanged(raw, attacker, playerFighter, false, false,
            rng.nextInt(100), DebugVars.balancedCombat, projectileNormal,
            projectileRecord != null ? projectileRecord.weaponFlags : 0, playerWerewolf);
        // OpenMW combat.cpp:248,265 @ f4bec41 (projectileHit): the launcher
        // wears on the shot's resolution, hit or miss. rangedStrike owns
        // the NPC-victim half; this covers shots landing on the player.
        if (shooterPlaced != null) {
            NpcActor shooterActor = byPlaced(shooterPlaced);
            if (shooterActor != null && !shooterActor.dead) {
                // Hit-attempt record for forced flee (aicombat.cpp:199-201
                // @ f4bec41), as at the melee site in actorStrike.
                shooterActor.hitAttemptOnPlayer = true;
                if (shooterActor.rangedWeaponObj != null) {
                    wearActorWeapon(shooterActor, shooterActor.rangedWeaponObj, raw, strike.hit);
                }
            }
        }
        pendingPlayerDamage += (float) strike.damage;
        pendingPlayerKnockdownStrikes.add(new float[]{(float) strike.damage, 0f});
        if (strike.hit && strike.damage > 0) {
            // OpenMW combat/local.lua:178-188 @ f4bec41: armor hit advances armor skill.
            pendingArmorHits++;
            // OpenMW combat/local.lua:182-192 @ f4bec41: picked armor piece wears.
            boolean normalWeapon = projectileNormal;
            double resisted = CombatRules.resistNormalWeaponDamage(raw, normalWeapon,
                playerFighter.resistNormalWeapons, playerFighter.weaknessToNormalWeapons);
            NpcActor rangedShooter = shooterPlaced == null ? null : byPlaced(shooterPlaced);
            if (rangedShooter == null
                    || GearWearRules.armorWearApplies(rangedShooter.creature,
                        rangedShooter.weaponObj != null, true)) {
                wearPlayerArmor(resisted, CombatRules.adjustDamageForArmor(resisted, playerFighter.armorRating));
            }
        }
        if (strike.hit && strike.damage > 0 && shooterPlaced != null && projectileRecord != null) {
            // combat.cpp:291-292 @ f4bec41: a landed projectile fires its
            // WhenStrikes enchantment on the victim (the player here).
            NpcActor shooterActor = byPlaced(shooterPlaced);
            if (shooterActor != null && !shooterActor.dead) {
                applyWeaponEnchantLines(shooterActor, playerEffects, playerTarget(false),
                    projectileRecord, attacker, true);
            }
        }
        if (strike.hit && strike.damage > 0 && shooterPlaced != null) {
            NpcActor shooterActor = byPlaced(shooterPlaced);
            if (shooterActor != null && !shooterActor.dead) {
                burnAttackerWithShields(shooterActor, attacker, playerEffects, true);
            }
        }
        return strike;
    }

    /** WhenStrikes enchantment on the projectile record (combat.cpp:49-69,292 @ f4bec41). */
    private boolean projectileEnchantWouldApply(EsmObject projectileRecord) {
        if (projectileRecord == null || currentCell == null || projectileRecord.enchantId == null
                || projectileRecord.enchantId.isEmpty()) {
            return false;
        }
        EsmEnchantment enchant = currentCell.enchants.get(
            projectileRecord.enchantId.toLowerCase(Locale.ROOT));
        return enchant != null && enchant.type == EsmEnchantment.WHEN_STRIKES;
    }

    // Spell application: every list lives here and delivery rolls on
    // combatRng into phase 83's parallel roll arrays. Range filters:
    // -1 all lines, 0/1/2 one range kind, 3 every non-self line.

    private void applyFiltered(List<EffectInstance> list, List<EsmEffect> lines, int rangeFilter,
                               EsmMagicEffect[] mgefs, String sourceId, MagicRules.Caster caster,
                               MagicRules.Target target) {
        applyFiltered(list, lines, rangeFilter, mgefs, sourceId, caster, target, null, null, -1, false, "", "", false);
    }

    /**
     * Delivery with OpenMW protections (spelleffects.cpp:332-363
     * @ f4bec41): each line walks the victim's live reflect and
     * absorb instances in order; the first successful roll reflects
     * the line to the caster list (marked ignore-reflect) or absorbs
     * it (restoring up to the spell cost in magicka when wired).
     * Protections need a distinct caster list; sites that cannot name
     * the caster pass null and lines simply land.
     */
    private void applyFiltered(List<EffectInstance> list, List<EsmEffect> lines, int rangeFilter,
                               EsmMagicEffect[] mgefs, String sourceId, MagicRules.Caster caster,
                               MagicRules.Target target, List<EffectInstance> casterList,
                               MagicRules.Target casterTarget, int absorbCost,
                               boolean absorbRestorePending, String casterRef, String itemRef,
                               boolean stackable) {
        if (list == null || lines == null) {
            return;
        }
        lineScratch.clear();
        for (EsmEffect line : lines) {
            if (rangeFilter < 0 || line.range == rangeFilter || (rangeFilter == 3 && line.range != 0)) {
                lineScratch.add(line);
            }
        }
        if (lineScratch.isEmpty()) {
            return;
        }
        if (magnitudeRollScratch.length < lineScratch.size()) {
            magnitudeRollScratch = new int[lineScratch.size()];
            resistRollScratch = new float[lineScratch.size()];
        }
        for (int i = 0; i < lineScratch.size(); i++) {
            EsmEffect line = lineScratch.get(i);
            int span = Math.max(0, line.magnMax - line.magnMin);
            magnitudeRollScratch[i] = combatRng.nextInt(span + 1);
            // spellresistance.cpp:57 @ f4bec41: closed float roll in [0,100].
            resistRollScratch[i] = combatRng.nextFloat() * 100f;
        }
        boolean protections = casterList != null && target != null && !target.isCaster;
        EffectInstances.Ctx ctx = new EffectInstances.Ctx(casterRef, itemRef, true);
        ctx.stackable = stackable;
        if (!protections) {
            EffectInstances.applyLinesEx(list, lineScratch, mgefs, sourceId, caster, target,
                magnitudeRollScratch, resistRollScratch, ctx);
            return;
        }
        String source = sourceId == null ? "" : sourceId.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < lineScratch.size(); i++) {
            EsmEffect line = lineScratch.get(i);
            // spelleffects.cpp:332-336 @ f4bec41: unreflectable kinds
            // (MEDT Flag_Unreflectable) never reflect.
            EsmMagicEffect incoming = MagicRules.mgefAt(mgefs, line.effectId);
            boolean unreflectable = incoming != null
                && (incoming.flags & MagicRules.FLAG_UNREFLECTABLE) != 0;
            boolean handled = false;
            for (EffectInstance inst : list) {
                if (inst == null) {
                    continue;
                }
                if (inst.effectId == MagicRules.EFFECT_REFLECT && !inst.ignoreReflect && !unreflectable && casterList != list
                    && MagicRules.protectionSucceeds(combatRng.nextInt(100), inst.lastRolled)) {
                    EffectInstances.applyLinesEx(casterList, List.of(line), mgefs, sourceId, caster,
                        casterTarget, new int[]{magnitudeRollScratch[i]}, new float[]{resistRollScratch[i]},
                        new EffectInstances.Ctx(refOfList(list), "", true));
                    for (EffectInstance created : casterList) {
                        if (created != null && created.effectId == line.effectId
                            && created.skill == line.skill && created.attribute == line.attribute
                            && source.equals(created.sourceId)) {
                            created.ignoreReflect = true;
                            created.ignoreAbsorb = true;
                        }
                    }
                    handled = true;
                    break;
                }
                if (inst.effectId == MagicRules.EFFECT_SPELL_ABSORPTION && !inst.ignoreAbsorb
                    && MagicRules.protectionSucceeds(combatRng.nextInt(100), inst.lastRolled)) {
                    if (absorbCost >= 0 && absorbRestorePending) {
                        pendingPlayerMagicka += Math.min(absorbCost, inst.lastRolled);
                    }
                    handled = true;
                    break;
                }
            }
            if (!handled) {
                EffectInstances.applyLinesEx(list, List.of(line), mgefs, sourceId, caster, target,
                    new int[]{magnitudeRollScratch[i]}, new float[]{resistRollScratch[i]}, ctx);
            }
        }
    }

    private MagicRules.Target actorTarget(NpcActor actor) {
        double willpower;
        double luck;
        if (actor.creature) {
            willpower = actor.stats.modifiedAttribute(2);
            luck = actor.stats.modifiedAttribute(7);
        } else {
            willpower = npcWillpower(actor);
            luck = npcLuck(actor);
        }
        double fatigueTerm = CombatRules.fatigueTerm(actor.vitals.fatigue, actor.vitals.baseFatigue);
        return new MagicRules.Target(willpower, luck, fatigueTerm, 100.0, false);
    }

    /** Stable identity for one placed actor, standing in for OpenMW's caster RefNum. */
    private static String actorRef(NpcActor actor) {
        return actor.placed == null ? "" : "pl" + System.identityHashCode(actor.placed);
    }

    /** Aggregated magnitude of one effect kind on one NPC by record id (derived disposition charm term). */
    public float npcEffectAggregate(String npcIdLower, int effectId) {
        if (npcIdLower == null) {
            return 0f;
        }
        for (NpcActor actor : actors) {
            if (actor.npcRecord != null && npcIdLower.equalsIgnoreCase(actor.npcRecord.id)) {
                return effectAggregate(actor.effects, effectId);
            }
        }
        return 0f;
    }

    private String refOfList(List<EffectInstance> effects) {
        if (effects == playerEffects) {
            return "player";
        }
        for (NpcActor actor : actors) {
            if (actor.effects == effects) {
                return actorRef(actor);
            }
        }
        return "";
    }

    private MagicRules.Target playerTarget(boolean selfCast) {
        double luck = playerFighter != null ? playerFighter.luck : 40;
        double fatigueTerm = playerFighter != null ? playerFighter.fatigueTerm : 1.0;
        return new MagicRules.Target(playerWillpower, luck, fatigueTerm, 100.0, selfCast);
    }

    /** OpenMW spellcasting.cpp:95 @ f4bec41: area radius in tes units (ceil of units-per-foot). */
    static float splashRadius(int area) {
        return io.github.jvmmw.actor.AreaEffectSelection.radiusTes(area);
    }

    static boolean inSplashRange(float dx, float dy, float dz, int area) {
        float radius = splashRadius(area);
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /**
     * OpenMW explodeSpell actor splash (spellcasting.cpp:40-125 @ f4bec41):
     * area lines land in full on every other actor inside the radius;
     * the caster and the direct target never splash themselves.
     * Center is in tes coordinates.
     */
    private void splashArea(List<EsmEffect> lines, String sourceId, EsmMagicEffect[] mgefs,
                            MagicRules.Caster caster, boolean byPlayer, int absorbCost, int range,
                            NpcActor ignore, NpcActor casterActor, boolean includePlayer,
                            float cx, float cy, float cz) {
        if (lines == null || mgefs == null) {
            return;
        }
        for (EsmEffect line : lines) {
            if (line == null || line.range != range || line.area <= 0) {
                continue;
            }
            List<EsmEffect> one = List.of(line);
            for (NpcActor other : actors) {
                if (other == null || other.dead || other == ignore || other == casterActor) {
                    continue;
                }
                float dx = other.tesPos[0] - cx;
                float dy = other.tesPos[2] + 64f * other.sz - cy;
                float dz = other.tesPos[1] - cz;
                if (!inSplashRange(dx, dy, dz, line.area)) {
                    continue;
                }
                if (byPlayer) {
                    applyFiltered(other.effects, one, -1, mgefs, sourceId, caster, actorTarget(other),
                        playerEffects, playerTarget(false), absorbCost, true, "player", "", false);
                } else {
                    applyFiltered(other.effects, one, -1, mgefs, sourceId, caster, actorTarget(other));
                }
                if (casterActor != null && casterActor != other) {
                    // Splash from an actor cast: retaliate on the caster
                    // (actorAttacked, mechanicsmanagerimp.cpp:1531-1555
                    // @ f4bec41), not on the player.
                    noteAttacker(other, casterActor);
                } else if (byPlayer) {
                    other.playerStruckMe = true;
                    if (!other.creature) {
                        other.hostile = true;
                    }
                    refreshCombatTarget(other);
                }
            }
            if (includePlayer) {
                float dx = playerX - cx;
                float dy = playerZ + 64f - cy;
                float dz = -playerY - cz;
                if (inSplashRange(dx, dy, dz, line.area)) {
                    applyFiltered(playerEffects, one, -1, mgefs, sourceId, caster, playerTarget(false));
                }
            }
        }
    }

    /** Target lines of a landed bolt on one actor. No instant damage; the tick lands it. */
    public boolean spellStrike(SceneNode targetPlaced, EsmSpell spell, EsmMagicEffect[] mgefs,
                               MagicRules.Caster caster, boolean byPlayer) {
        return spellStrike(targetPlaced, spell, mgefs, caster, byPlayer, null);
    }

    public boolean spellStrike(SceneNode targetPlaced, EsmSpell spell, EsmMagicEffect[] mgefs,
                               MagicRules.Caster caster, boolean byPlayer, SceneNode casterPlaced) {
        return spellStrike(targetPlaced, spell, mgefs, caster, byPlayer, casterPlaced,
            Float.NaN, Float.NaN, Float.NaN);
    }

    /**
     * Bolt strike with the exact GL hit point: splash centers there
     * (projectilemanager.cpp:598 + spellcasting.cpp:96-97 @ f4bec41);
     * a non-finite point keeps the victim-chest fallback.
     */
    public boolean spellStrike(SceneNode targetPlaced, EsmSpell spell, EsmMagicEffect[] mgefs,
                               MagicRules.Caster caster, boolean byPlayer, SceneNode casterPlaced,
                               float hitGlX, float hitGlY, float hitGlZ) {
        NpcActor actor = byPlaced(targetPlaced);
        if (actor == null || actor.dead || spell == null) {
            return false;
        }
        if (byPlayer) {
            applyFiltered(actor.effects, spell.effects, 2, mgefs, spell.id, caster, actorTarget(actor),
                playerEffects, playerTarget(false), MagicRules.spellCost(spell, mgefs), true, "player", "", false);
        } else {
            applyFiltered(actor.effects, spell.effects, 2, mgefs, spell.id, caster, actorTarget(actor));
        }
        NpcActor casterActor = casterPlaced == null ? null : byPlaced(casterPlaced);
        float[] center = new float[3];
        io.github.jvmmw.actor.BoltHitCenteringRules.splashCenterTes(hitGlX, hitGlY, hitGlZ,
            actor.tesPos[0], actor.tesPos[2] + 64f * actor.sz, actor.tesPos[1], center);
        splashArea(spell.effects, spell.id, mgefs, caster, byPlayer,
            MagicRules.spellCost(spell, mgefs), 2, actor, casterActor, !byPlayer,
            center[0], center[1], center[2]);
        if (byPlayer) {
            actor.playerStruckMe = true;
            if (!actor.creature) {
                actor.hostile = true;
            }
            refreshCombatTarget(actor);
        } else if (casterActor != null && casterActor != actor) {
            // NPC bolt: retaliate on the caster, not the player
            // (mechanicsmanagerimp.cpp:1531-1555 @ f4bec41).
            noteAttacker(actor, casterActor);
        }
        if (hitListener != null && actor.cellRef != null) {
            NpcActor casterActorForHit = casterPlaced == null ? null : byPlaced(casterPlaced);
            hitListener.onActorHit(actor.cellRef,
                    casterActorForHit == null ? null : casterActorForHit.cellRef);
        }
        playHitAnim(actor);
        if (byPlayer) {
            noteSpellResult(targetPlaced);
        }
        return true;
    }

    /** Target lines of an NPC bolt arriving on the player. The player tick lands them. */
    public void spellHitPlayer(EsmSpell spell, EsmMagicEffect[] mgefs, MagicRules.Caster caster) {
        spellHitPlayer(spell, mgefs, caster, null, Float.NaN, Float.NaN, Float.NaN);
    }

    public void spellHitPlayer(EsmSpell spell, EsmMagicEffect[] mgefs, MagicRules.Caster caster,
                               SceneNode casterPlaced) {
        spellHitPlayer(spell, mgefs, caster, casterPlaced, Float.NaN, Float.NaN, Float.NaN);
    }

    /** Player bolt impact; splash centers on the exact GL hit point when usable. */
    public void spellHitPlayer(EsmSpell spell, EsmMagicEffect[] mgefs, MagicRules.Caster caster,
                               SceneNode casterPlaced, float hitGlX, float hitGlY, float hitGlZ) {
        if (spell == null) {
            return;
        }
        // Absorb can block the bolt; reflect against the NPC caster still
        // needs the caster effect list at the hit site (ledgered).
        applyFiltered(playerEffects, spell.effects, 2, mgefs, spell.id, caster, playerTarget(false),
            playerEffects, null, -1, false, "", "", false);
        NpcActor casterActor = casterPlaced == null ? null : byPlaced(casterPlaced);
        float[] center = new float[3];
        io.github.jvmmw.actor.BoltHitCenteringRules.splashCenterTes(hitGlX, hitGlY, hitGlZ,
            playerX, playerZ + 64f, -playerY, center);
        splashArea(spell.effects, spell.id, mgefs, caster, false,
            MagicRules.spellCost(spell, mgefs), 2, null, casterActor, false,
            center[0], center[1], center[2]);
    }

    /** Terrain-impact explosion (spellcasting.cpp:40-125 @ f4bec41): no direct target. GL point. */
    public void spellExplodeAt(float px, float py, float pz, EsmSpell spell, EsmMagicEffect[] mgefs,
                               MagicRules.Caster caster, boolean byPlayer, SceneNode casterPlaced) {
        NpcActor casterActor = casterPlaced == null ? null : byPlaced(casterPlaced);
        splashArea(spell == null ? null : spell.effects, spell == null ? "" : spell.id, mgefs, caster,
            byPlayer, spell == null ? -1 : MagicRules.spellCost(spell, mgefs), 2, null, casterActor,
            !byPlayer, px, py, -pz);
    }

    /**
     * Beyond-range trap self-cast splash (actiontrap.cpp:20-27 +
     * spellcasting.cpp:436-439 @ f4bec41): caster == target == trap
     * source (a non-actor), so self/touch AREA lines splash around
     * the trap feet; the range-2 bolt aborts zero-direction upstream
     * (projectilemanager.cpp:329-333) and area-0 lines land on the
     * trap object upstream (no Java actor — dropped, retained
     * divergence). Center is in TES coordinates.
     */
    public void trapExplodeAt(float tesX, float tesY, float tesZ, EsmSpell spell,
                              EsmMagicEffect[] mgefs, MagicRules.Caster caster) {
        splashArea(spell == null ? null : spell.effects, spell == null ? "" : spell.id, mgefs, caster,
            false, spell == null ? -1 : MagicRules.spellCost(spell, mgefs), 0, null, null,
            true, tesX, tesZ, tesY);
        splashArea(spell == null ? null : spell.effects, spell == null ? "" : spell.id, mgefs, caster,
            false, spell == null ? -1 : MagicRules.spellCost(spell, mgefs), 1, null, null,
            true, tesX, tesZ, tesY);
    }

    /** Touch lines delivered into the melee reach arc. A passive NPC victim turns hostile. */
    public boolean touchStrike(SceneNode targetPlaced, List<EsmEffect> lines, EsmMagicEffect[] mgefs,
                               String sourceId, MagicRules.Caster caster) {
        return touchStrike(targetPlaced, lines, mgefs, sourceId, caster,
            io.github.jvmmw.actor.TrapTouchRules.decide(
                io.github.jvmmw.actor.TrapTouchRules.CasterKind.PLAYER, false));
    }

    /** Touch strike with resolved caster flags (actor.TrapTouchRules; trap sources are never byPlayer). */
    public boolean touchStrike(SceneNode targetPlaced, List<EsmEffect> lines, EsmMagicEffect[] mgefs,
                               String sourceId, MagicRules.Caster caster,
                               io.github.jvmmw.actor.TrapTouchRules.Decision flags) {
        NpcActor actor = byPlaced(targetPlaced);
        if (actor == null || actor.dead) {
            return false;
        }
        int absorbCost = -1;
        if (currentCell != null && sourceId != null) {
            EsmSpell source = currentCell.spells.get(sourceId.toLowerCase(java.util.Locale.ROOT));
            if (source != null) {
                absorbCost = MagicRules.spellCost(source, mgefs);
            }
        }
        if (flags.wirePlayerProtections()) {
            applyFiltered(actor.effects, lines, 1, mgefs, sourceId, caster, actorTarget(actor),
                playerEffects, playerTarget(false), absorbCost,
                flags.absorbRestorePending(), flags.casterRef(), "", false);
        } else {
            applyFiltered(actor.effects, lines, 1, mgefs, sourceId, caster, actorTarget(actor));
        }
        float[] meleeCenter = new float[3];
        io.github.jvmmw.actor.BoltHitCenteringRules.meleeSplashCenterTes(Float.NaN, Float.NaN,
            Float.NaN, actor.tesPos[0], actor.tesPos[2] + 64f * actor.sz, actor.tesPos[1],
            meleeCenter);
        splashArea(lines, sourceId, mgefs, caster, flags.byPlayer(), absorbCost, 1, actor, null,
            flags.includePlayer(), meleeCenter[0], meleeCenter[1], meleeCenter[2]);
        queueFlash(actor.tesPos[0], actor.tesPos[2] + 64f * actor.sz, -actor.tesPos[1],
            lines.isEmpty() ? 4 : ProjectilePool.elementIndex(lines.get(0).effectId));
        if (flags.setsPlayerStruckMe()) {
            actor.playerStruckMe = true;
            if (flags.marksHostile() && !actor.creature) {
                actor.hostile = true;
            }
            refreshCombatTarget(actor);
        }
        return true;
    }

    /** Lines landing on the player list: self delivery and NPC bolt impacts. */
    public void applyPlayerSpell(List<EsmEffect> lines, int rangeFilter, EsmMagicEffect[] mgefs,
                                 String sourceId, MagicRules.Caster caster, boolean selfCast,
                                 boolean stackable) {
        applyFiltered(playerEffects, lines, rangeFilter, mgefs, sourceId, caster, playerTarget(selfCast),
            null, null, -1, false, selfCast ? "player" : "", "", stackable);
        if (selfCast && !stackable) {
            // RT_Self explodes around the caster (spellcasting.cpp:40-125
            // @ f4bec41); potions/ingredients pass stackable and never splash.
            splashArea(lines, sourceId, mgefs, caster, true, -1, 0, null, null, false,
                playerX, playerZ + 64f, -playerY);
        }
        if (selfCast && !lines.isEmpty()) {
            queueFlash(playerX, playerZ + 64f, -playerY,
                ProjectilePool.elementIndex(lines.get(0).effectId));
        }
    }

    /** Queue one glow flash (GL point, element kind) for the cell builder to spawn into the pool. */
    private void queueFlash(float px, float py, float pz, int element) {
        if (pendingFlashCount >= PENDING_FLASHES) {
            return;
        }
        int i = pendingFlashCount++;
        pendingFlashPos[i * 3] = px;
        pendingFlashPos[i * 3 + 1] = py;
        pendingFlashPos[i * 3 + 2] = pz;
        pendingFlashKind[i] = element;
    }

    /** Queue one failed-cast fizzle puff (kind -1) for the cell builder. */
    private void queueFizzle(float px, float py, float pz) {
        queueFlash(px, py, pz, -1);
    }

    /** Spawn every queued flash into the pool and clear the queue. */
    void drainFlashes(ProjectilePool pool) {
        for (int i = 0; i < pendingFlashCount; i++) {
            float x = pendingFlashPos[i * 3];
            float y = pendingFlashPos[i * 3 + 1];
            float z = pendingFlashPos[i * 3 + 2];
            if (pendingFlashKind[i] < 0) {
                pool.spawnFizzle(x, y, z);
                if (particleBursts != null) {
                    particleBursts.spawnBurst(x, y, z, ProjectilePool.FIZZLE_KIND,
                        0f, 0f, 0f, 6f);
                }
            } else {
                pool.spawnFlash(x, y, z, pendingFlashKind[i]);
                if (particleBursts != null) {
                    particleBursts.spawnBurst(x, y, z, pendingFlashKind[i],
                        0f, 0f, 0f, 10f);
                }
            }
        }
        pendingFlashCount = 0;
    }

    /**
     * The player's landed when-strikes weapon enchantment: touch and
     * target lines to the victim, self lines to the player, no cast
     * roll (the physical hit already connected). Charge deferred.
     */
    /**
     * Player on-strike enchantment (combat.cpp:49-69 @ f4bec41).
     * Melee pays charge through the cast window; projectiles fire
     * free. Returns true when the lines landed, which also banks
     * one Enchant train for the app drain.
     */
    public boolean applyWeaponEnchantByPlayer(SceneNode victimPlaced, EsmObject weapon,
                                              boolean projectileFree) {
        if (victimPlaced == null || weapon == null || currentCell == null
            || weapon.enchantId == null || weapon.enchantId.isEmpty()) {
            return false;
        }
        EsmEnchantment enchant = currentCell.enchants.get(weapon.enchantId.toLowerCase(Locale.ROOT));
        if (enchant == null || enchant.type != EsmEnchantment.WHEN_STRIKES) {
            return false;
        }
        NpcActor victim = byPlaced(victimPlaced);
        if (victim == null || victim.dead) {
            return false;
        }
        int castCost = MagicRules.effectiveEnchantmentCastCost(enchant, currentCell.magicEffectsByIndex,
            playerSkills != null ? playerSkills[PlayerStats.SKILL_ENCHANT] : 10);
        ItemUnit wornUnit = playerWornUnits.get(EquipRules.SLOT_CARRIED_RIGHT);
        if (wornUnit == null && playerStore != null) {
            wornUnit = playerStore.search(weapon.id);
        }
        boolean paid = wornUnit != null
            ? io.github.jvmmw.actor.EnchantmentChargeRules.spend(wornUnit, enchant,
                currentCell.magicEffectsByIndex, castCost, projectileFree)
            : MagicRules.spendEnchantmentCharge(playerInstanceFor(weapon), enchant,
                currentCell.magicEffectsByIndex, castCost, projectileFree, false);
        if (!paid) {
            return false;
        }
        pendingEnchantStrikes++;
        MagicRules.Caster caster = new MagicRules.Caster(playerWillpower,
            playerFighter != null ? playerFighter.luck : 40,
            playerFighter != null ? playerFighter.fatigueTerm : 1.0, 100.0);
        EsmMagicEffect[] mgefs = currentCell.magicEffectsByIndex;
        applyFiltered(victim.effects, enchant.effects, 3, mgefs, enchant.id, caster, actorTarget(victim),
            playerEffects, playerTarget(false), -1, false, "player", weapon.id, false);
        applyFiltered(playerEffects, enchant.effects, 0, mgefs, enchant.id, caster, playerTarget(true),
            null, null, -1, false, "player", weapon.id, false);
        // Area lines explode around the hit point (spellcasting.cpp:96-97
        // @ f4bec41), direct victim excluded. No tracked contact point:
        // victim-chest fallback via the delegate.
        float[] center = new float[3];
        io.github.jvmmw.actor.BoltHitCenteringRules.meleeSplashCenterTes(Float.NaN, Float.NaN,
            Float.NaN, victim.tesPos[0], victim.tesPos[2] + 64f * victim.sz, victim.tesPos[1],
            center);
        splashArea(enchant.effects, enchant.id, mgefs, caster, true, -1, 2,
            victim, null, false, center[0], center[1], center[2]);
        return true;
    }

    /**
     * OpenMW combat.cpp:265 @ f4bec41 (projectileHit with no valid
     * victim): a shot that meets only world still wears the bow
     * by the miss amount. Called by the projectile pool on world
     * impacts; lifetime expiry wears nothing.
     */
    public void projectileWorldWear(boolean byPlayer, SceneNode shooterPlaced, EsmObject weapon) {
        if (weapon == null) {
            return;
        }
        if (byPlayer) {
            wearPlayerWeapon(weapon, 0.0, false);
            return;
        }
        NpcActor shooter = shooterPlaced == null ? null : byPlaced(shooterPlaced);
        if (shooter != null && shooter.rangedWeaponObj != null) {
            wearActorWeapon(shooter, shooter.rangedWeaponObj, 0.0, false);
        }
    }

    /** Source spell type by lowercase id for cure and dispel purges (spelleffects.cpp:439-469 @ f4bec41). */
    private final java.util.function.Function<String, Integer> spellTypeOf = id -> {
        EsmSpell spell = currentCell == null ? null : currentCell.spells.get(id);
        return spell == null ? null : spell.type;
    };

    /** Weather sun visibility handed in per frame (spelleffects.cpp:756 @ f4bec41). */
    private float sunVisibilityNow = 1f;

    public void setSunVisibility(float visibility) {
        sunVisibilityNow = visibility;
    }

    /**
     * Sun-damage scale (spelleffects.cpp:750-766 @ f4bec41): exterior and
     * quasi-exterior cells only; the risen percentage comes from the
     * weather cycle's own curve and visibility from the live weather.
     */
    private float sunDamageScale() {
        if (currentCell == null || currentCell.interior) {
            return 0f;
        }
        return MagicRules.sunDamageScale(ClearCycle.sunPercentage(hoursPassedNow), sunVisibilityNow);
    }

    private final java.util.List<io.github.jvmmw.actor.WornConstantEffects.Grant> wornScratch = new java.util.ArrayList<>();
    private final java.util.List<io.github.jvmmw.actor.WornConstantEffects.WornUnit> wornUnitScratch = new java.util.ArrayList<>();
    private final Map<String, EsmSpell> spellStoreScratch = new java.util.HashMap<>();

    /** Per-unit constant grants of everything the actor wears or holds. */
    private java.util.List<io.github.jvmmw.actor.WornConstantEffects.Grant> wornConstantEffects(NpcActor actor, EsmFile.LoadedCell cell) {
        wornScratch.clear();
        if (cell != null) {
            wornUnitScratch.clear();
            if (actor.armorBySlot != null) {
                wornUnitScratch.addAll(io.github.jvmmw.actor.WornConstantEffects.fromUnits(actor.armorBySlot.values(),
                    u -> u.obj != null ? u.obj
                        : cell.objects.get(u.recordId.toLowerCase(java.util.Locale.ROOT)),
                    id -> cell.enchants.get(id)));
            }
            wornUnitScratch.add(weaponConstant(actor.weaponObj, "weapon:right", cell));
            wornUnitScratch.add(weaponConstant(actor.rangedWeaponObj, "weapon:ranged", cell));
            wornScratch.addAll(io.github.jvmmw.actor.WornConstantEffects.desired(wornUnitScratch));
        }
        return wornScratch;
    }

    private static io.github.jvmmw.actor.WornConstantEffects.WornUnit weaponConstant(EsmObject obj, String key, EsmFile.LoadedCell cell) {
        EsmEnchantment ench = null;
        if (obj != null && obj.enchantId != null && !obj.enchantId.isEmpty()) {
            ench = cell.enchants.get(obj.enchantId.toLowerCase(java.util.Locale.ROOT));
        }
        return new io.github.jvmmw.actor.WornConstantEffects.WornUnit(key, obj == null ? "" : obj.id, ench);
    }

    /** The actor's spell-store records present in this cell, keyed by lowercase spell id. */
    private Map<String, EsmSpell> actorSpellStore(NpcActor actor, EsmFile.LoadedCell cell) {
        spellStoreScratch.clear();
        if (cell != null && actor.spells != null) {
            for (String id : actor.spells.getSpells()) {
                EsmSpell spell = cell.spells.get(id.toLowerCase(java.util.Locale.ROOT));
                if (spell != null) {
                    spellStoreScratch.put(spell.id.toLowerCase(java.util.Locale.ROOT), spell);
                }
            }
        }
        return spellStoreScratch;
    }

    /** Player instance tick from the app combat timers. Allocates nothing. */
    public void tickPlayerEffects(float dt, io.github.jvmmw.actor.ActorVitals vitals, ActorStats stats) {
        playerEffectStats = stats;
        if (stats != null) {
            stats.tickKnockdown(dt);
        }
        EffectInstances.tick(playerEffects, vitals, stats, dt, DebugVars.combat, combatRng,
            spellTypeOf, sunDamageScale());
    }

    /** Latest player known-spell map from the app (disease.hpp:42 skip check). */
    private Map<String, EsmSpell> playerKnownSpells;

    /** Worn constant effects and spell-store grants for the player (activespells.cpp:245-349 @ f4bec41). */
    public void refreshPlayerConstantEffects(java.util.List<io.github.jvmmw.actor.WornConstantEffects.Grant> worn,
                                             Map<String, EsmSpell> known, EsmMagicEffect[] mgefs) {
        playerKnownSpells = known;
        EffectInstances.refreshEquipmentUnits(playerEffects, playerEffectStats, "player", worn, mgefs, combatRng);
        EffectInstances.refreshSpellStore(playerEffects, playerEffectStats, "player", known, mgefs, combatRng);
    }

    /** Live player instances for read-only diagnostics. */
    public List<EffectInstance> playerEffectsLive() {
        return playerEffects;
    }

    /** Live instances on the player (F3 readout). */
    public int playerEffectCount() {
        return playerEffects.size();
    }

    /** Drop every player instance (death respawn, cell change), reversing landed pool writes first. Bonuses are the caller's to zero. */
    public void clearPlayerEffects() {
        EffectInstances.clear(playerEffects, playerEffectStats);
    }

    /** Whether the player may cast this spell again under the non-recastable rule. */
    public boolean playerCanRecast(EsmSpell spell, EsmMagicEffect[] mgefs) {
        return EffectInstances.canRecast(playerEffects, spell, mgefs);
    }

    /** Rolled sum over the player list for one effect kind, skill and attribute ignored. */
    public float playerEffectAggregate(int effectId) {
        return effectAggregate(playerEffects, effectId);
    }

    private static float effectAggregate(List<EffectInstance> list, int effectId) {
        // Aggregated pools with per-add truncation (magiceffects.cpp @ f4bec41).
        return io.github.jvmmw.actor.MagicEffects.magnitudeOf(list, effectId);
    }

    /** NPC Willpower for cast and target rolls. Autocalc records take the snapshot fallback. */
    private static double npcWillpower(NpcActor actor) {
        EsmNpc npc = actor.npcRecord;
        return npc == null || npc.autocalc ? 40 : actor.stats.modifiedAttribute(2);
    }

    private static double npcLuck(NpcActor actor) {
        EsmNpc npc = actor.npcRecord;
        return npc == null || npc.autocalc ? 40 : actor.stats.modifiedAttribute(7);
    }

    /** School skills into the reused scratch. Autocalc records take the ranged fallback row. */
    private void fillSchoolScratch(NpcActor actor) {
        EsmNpc npc = actor.npcRecord;
        if (npc == null) {
            // Creature casters rate schools from NPDT mMagic
            // (creature.cpp:758-763 @ f4bec41), not the flat fallback.
            int[] creatureSchools = io.github.jvmmw.actor.CreatureSchoolRules.schoolSkills(actor.creaRecord);
            if (creatureSchools != null) {
                System.arraycopy(creatureSchools, 0, schoolScratch, 0,
                    Math.min(creatureSchools.length, schoolScratch.length));
                return;
            }
        }
        if (npc == null || npc.autocalc) {
            for (int school = 0; school < schoolScratch.length; school++) {
                schoolScratch[school] = 20;
            }
            return;
        }
        for (int school = 0; school < MagicRules.SCHOOL_SKILL.length; school++) {
            schoolScratch[school] = (int) actor.stats.modifiedSkill(MagicRules.SCHOOL_SKILL[school]);
        }
    }

    private static boolean hasTargetLine(EsmSpell spell) {
        for (EsmEffect line : spell.effects) {
            if (line.range == 2) {
                return true;
            }
        }
        return false;
    }

    /** Range name of the spell's first line, for the cast clip choice. */
    static String firstRangeName(EsmSpell spell) {
        if (spell == null || spell.effects.isEmpty()) {
            return "target";
        }
        int range = spell.effects.get(0).range;
        return range >= 0 && range < MagicRules.RANGE_NAMES.length ? MagicRules.RANGE_NAMES[range] : "target";
    }

    /**
     * Cast clip for one actor: the spellcast segment for the first
     * line's range kind, then a plain spellcast start/stop, then the
     * hand-to-hand segment. Shipped kf probe (xbase_anim.kf, phase 84):
     * the spellcast group exists with Self, Touch, and Target Start,
     * Release, and Stop keys. Firing never waits on a clip.
     */
    private void playCastAnim(NpcActor actor, String firstRange) {
        if (actor == null) {
            return;
        }
        String type = firstRange == null || firstRange.isEmpty() ? "target" : firstRange;
        boolean ok = playGroup(actor, "spellcast", type + " start", type + " release", false, true)
            || playGroup(actor, "spellcast", "start", "stop", false, false);
        if (!ok) {
            ok = playGroup(actor, "handtohand", "start", "stop", false, false);
        }
        if (ok) {
            actor.specialIdle = true;
        }
    }

    // Package-private for the kill-stamp test; every death funnels here.
    void kill(NpcActor actor) {
        // First transition to dead only (creaturestats.cpp:179-184 @
        // f4bec41: mTimeOfDeath stamps when !mDead): the per-frame
        // vitals-dead path re-enters kill() on an already-dead actor
        // and must not restamp.
        if (!actor.dead) {
            stampTimeOfDeath(actor);
        }
        actor.dead = true;
        if (deathListener != null && actor.cellRef != null) {
            deathListener.onActorDied(actor.cellRef);
        }
        actor.hostile = false;
        actor.combatTarget = null;
        actor.lastAttacker = null;
        actor.playerStruckMe = false;
        actor.hitAttemptOnPlayer = false;
        actor.fleeForced = false;
        stopAttack(actor);
        actor.attackCooldownLeft = 0f;
        actor.castCooldownLeft = 0f;
        actor.walking = false;
        actor.moving = false;
        actor.playingWalk = false;
        actor.waypoints.clear();
        if (!playDeathAnim(actor)) {
            pose(actor, 0f);
            actor.idle = null;
        }
    }

    /**
     * OpenMW getHitContact (combat.cpp:608-710 @ f4bec41) for the player:
     * nearest actor by bounds distance inside melee reach, the sine arc,
     * vertical head and feet angles, and line of sight. Null swings at air.
     * The eye argument is kept for call-site compatibility; contact works
     * from the actor eye level as OpenMW does.
     */
    public SceneNode meleeTarget(float reach, Vector3 eyeGl, float fwdX, float fwdY) {
        NpcActor best = null;
        float minDist = Float.MAX_VALUE;
        float eyeZ = playerZ + playerHalfZ * 2f * 0.85f;
        for (NpcActor actor : actors) {
            if (actor.dead || !playerKnown) {
                continue;
            }
            float dx = actor.tesPos[0] - playerX;
            float dy = actor.tesPos[1] - playerY;
            float dz = actor.tesPos[2] - playerZ;
            float center = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float dist = CombatRules.distanceToBounds(center, playerHalfY, actor.halfY);
            if (dist >= minDist || !CombatRules.isInMeleeReach(Math.abs(dz), dist, reach)) {
                continue;
            }
            if (!CombatRules.inHitArc(fwdX, fwdY, dx, dy)) {
                continue;
            }
            if (!playerCanMoveByZ && !verticalContactOk(playerVerticalAngle,
                    playerX, playerY, eyeZ, actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], actor.halfZ)) {
                continue;
            }
            if (BulletWorld.blockedSegment(playerX, playerZ + playerHalfZ * 1.9f, -playerY,
                actor.tesPos[0], actor.tesPos[2] + actor.halfZ * 1.9f, -actor.tesPos[1])) {
                continue;
            }
            minDist = dist;
            best = actor;
        }
        if (best != null) {
            // combat.cpp:694-707: a random point on the plane facing the attacker.
            float dirX = playerX - best.tesPos[0];
            float dirY = playerY - best.tesPos[1];
            float dirZ = playerZ - best.tesPos[2];
            float len = (float) Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
            if (len > 0f) {
                dirX /= len;
                dirY /= len;
                dirZ /= len;
            } else {
                dirX = 0f;
                dirY = 0f;
                dirZ = 0f;
            }
            float xOffset = (combatRng.nextFloat() * 2f - 1f) * 0.25f;
            float zOffset = 0.6f + (combatRng.nextFloat() * 2f - 1f) * 0.4f;
            lastMeleeHitPos.set(
                best.tesPos[0] + dirX * best.halfY + best.halfX * 2f * xOffset,
                best.tesPos[1] + dirY * best.halfY,
                best.tesPos[2] + dirZ * best.halfY + best.halfZ * 2f * zOffset);
        }
        return best == null ? null : best.placed;
    }


    /** Pick aim center for one actor: standing chest point, or the
     *  lying body's midpoint when downed (mirrors the pick clamp). */
    private static Vector3 pickCenterVec(NpcActor actor, Vector3 out) {
        boolean downed = actor.dead
            || (actor.stats != null && actor.stats.getKnockedDown());
        if (downed) {
            float cx = actor.tesPos[0] + (float) Math.sin(actor.yaw) * 45f * actor.sz;
            float cz = -actor.tesPos[1] - (float) Math.cos(actor.yaw) * 45f * actor.sz;
            return out.set(cx, actor.tesPos[2] + 24f * actor.sz, cz);
        }
        return out.set(actor.tesPos[0], actor.tesPos[2] + 90f * actor.sz, -actor.tesPos[1]);
    }

    /** Corpse pick for E: nearest dead NPC in door range, loot holder built once. */
    public CorpsePick nearestCorpse(Vector3 origin, Vector3 direction, EsmFile.LoadedCell cell, float maxDist) {
        pickRay.set(origin, direction);
        NpcActor best = null;
        float bestDist = maxDist;
        float bestScore = Float.POSITIVE_INFINITY;
        for (NpcActor actor : actors) {
            // Batch-next21 slice 1 (B): dead creatures are lootable
            // too (mwclass/creature.cpp:475-483 @ f4bec41); the old
            // creature skip is dropped. Their contents come from the
            // NPCO projection in corpseContents. Knocked-out actors
            // loot too (mwclass/npc.cpp:883-884 @ f4bec41 ActionOpen
            // when knocked down and not in combat with the player).
            boolean knockedDown = actor.stats != null && actor.stats.getKnockedDown();
            if (!lootSyncEligible(actor.dead, knockedDown)) {
                continue;
            }
            pickBox.inf();
            actor.placed.collectAabb(pickBox);
            clampPickBoxToCapsule(actor);
            boolean boxHit = Intersector.intersectRayBounds(pickRay, pickBox, pickHit);
            if (!boxHit) {
                // Lying bodies can miss the clamped box entirely (mesh
                // union sprawl disjoint from the fall-line clamp):
                // fall back to a sphere at the lying center.
                pickCenterVec(actor, pickCenter);
                if (!Intersector.intersectRaySphere(pickRay, pickCenter,
                    115f * Math.max(actor.sx, actor.sy), pickHit)) {
                    continue;
                }
            }
            float dist = origin.dst(pickHit);
            if (dist > maxDist) {
                continue;
            }
            // Adjacent corpses overlap boxes: the aimed-at body wins by
            // ray-to-center distance, not by box entry point (a lying
            // neighbor's box front can sit nearer the eye than the
            // aimed body's center).
            pickCenterVec(actor, pickCenter);
            float t = pickCenter.dot(direction) - origin.dot(direction);
            if (t < 0f) {
                t = 0f;
            }
            pickClosest.set(direction).scl(t).add(origin);
            float score = pickClosest.dst(pickCenter);
            if (score >= bestScore) {
                continue;
            }
            best = actor;
            bestDist = dist;
            bestScore = score;
        }
        if (best == null) {
            return null;
        }
        if (best.corpse == null) {
            best.corpse = buildCorpse(best, cell);
        }
        CorpsePick pick = new CorpsePick(best.corpse, bestDist);
        pick.cellRef = best.cellRef;
        return pick;
    }

    /**
     * Corpse contents projected from the actor store: one ContItem per
     * live entry with a positive signed count, gold excluded (gold
     * folds into the single gold_001 entry at fill, containerstore.cpp:
     * 488-502 @ f4bec41). Unseeded actors project the template counts,
     * as before. Per-unit condition and charge do not survive the
     * ContItem projection; the corpse store fills from these templates
     * on open.
     */
    /**
     * Live per-actor inventory store for barter exact-entry trades:
     * the same ContainerStore combat wear and recharge mutate, so a
     * sold sword leaves the actor's hands (inventorystore.cpp:547-565
     * @ f4bec41). Null when no seeded actor matches the NPC id.
     */
    public ContainerStore storeForNpc(String npcIdLower) {
        if (npcIdLower == null || npcIdLower.isEmpty()) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (actor.storeSeeded && actor.store != null && actor.npcRecord != null
                    && actor.npcRecord.id != null
                    && npcIdLower.equals(actor.npcRecord.id.toLowerCase(Locale.ROOT))) {
                return actor.store;
            }
        }
        return null;
    }

    static List<EsmObject.ContItem> corpseContents(NpcActor actor) {
        List<EsmObject.ContItem> contents = new ArrayList<>();
        if (actor.storeSeeded && actor.store != null) {
            for (ItemUnit entry : actor.store.liveEntries()) {
                int count = entry.getCount(false);
                if (count <= 0 || ContainerStore.GOLD_ID.equals(entry.recordId)) {
                    continue;
                }
                contents.add(new EsmObject.ContItem(entry.recordId, count));
            }
            return contents;
        }
        // Batch-next21 slice 1 (B8): keyed on npcRecord == null —
        // creatures project their NPCO counts (creature.cpp:172
        // @ f4bec41); the gold pool is barter money, never loot here.
        EsmNpc npc = actor.npcRecord;
        Map<String, Integer> counts;
        if (npc != null) {
            counts = npc.inventoryCounts;
        } else if (actor.creaRecord != null) {
            counts = actor.creaRecord.inventoryCounts;
        } else {
            counts = Map.of();
        }
        Map<String, Integer> merged = new HashMap<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (entry.getKey() != null) {
                merged.put(entry.getKey(), entry.getValue() == null ? 0 : entry.getValue());
            }
        }
        // Spent projectiles stored by a connected hit (combat.cpp:296-302
        // @ f4bec41) landed in this actor's store after spawning. An
        // unseeded store starts empty, so its live entries are purely
        // post-spawn additions merged over the template counts here.
        if (actor.store != null) {
            for (ItemUnit entry : actor.store.liveEntries()) {
                if (entry == null || entry.recordId == null) {
                    continue;
                }
                int added = entry.getCount(false);
                if (added > 0) {
                    merged.merge(entry.recordId, added, Integer::sum);
                }
            }
        }
        for (Map.Entry<String, Integer> entry : merged.entrySet()) {
            String id = entry.getKey();
            int count = entry.getValue() == null ? 0 : entry.getValue();
            if (id == null || count <= 0 || "gold_001".equalsIgnoreCase(id)) {
                continue;
            }
            contents.add(new EsmObject.ContItem(id, count));
        }
        return contents;
    }

    private static ContainerOpen.Placed buildCorpse(NpcActor actor, EsmFile.LoadedCell cell) {
        List<EsmObject.ContItem> contents = corpseContents(actor);
        String title = cell == null ? "" : displayName(actor, cell);
        if (title.isEmpty()) {
            title = actor.placed.name == null ? "" : actor.placed.name;
        }
        String refId = actor.placed.name == null ? "" : actor.placed.name;
        return ContainerOpen.corpse(actor.placed, refId, title, contents);
    }

    public static final class CorpsePick {
        public final ContainerOpen.Placed placed;
        public final float dist;
        /**
         * Batch-next21 slice 1: the dead actor's placement ref,
         * stamped at the pick site (mirrors ActorPick.cellRef) so the
         * E dispatch can offer the corpse to scripted activation.
         * Null when unstamped (tests only).
         */
        public io.github.jvmmw.esm.CellRef cellRef;

        CorpsePick(ContainerOpen.Placed placed, float dist) {
            this.placed = placed;
            this.dist = dist;
        }
    }

    private NpcActor byPlaced(SceneNode placed) {
        if (placed == null) {
            return null;
        }
        for (NpcActor actor : actors) {
            if (actor.placed == placed) {
                return actor;
            }
        }
        return null;
    }

    /**
     * Angle of a target direction against a forward, in degrees from -180 to
     * 180. Zero is straight ahead, positive turns toward the defender's right
     * (east of a north facing), negative toward the left. The shield arc in
     * {@link CombatRules#blockAngleOk} takes this sign.
     */
    static double attackAngleDeg(double fwdX, double fwdY, double dx, double dy) {
        double angle = Math.toDegrees(Math.atan2(dx, dy) - Math.atan2(fwdX, fwdY));
        while (angle > 180.0) {
            angle -= 360.0;
        }
        while (angle <= -180.0) {
            angle += 360.0;
        }
        return angle;
    }

    /** Defender side of a strike for this actor. Skill and swing fields stay zeroed. */
    private static CombatRules.Fighter snapshot(NpcActor actor) {
        CombatRules.Fighter fighter = new CombatRules.Fighter();
        if (actor.creature) {
            EsmCreature crea = actor.creaRecord;
            fighter.strength = (int) actor.stats.modifiedAttribute(0);
            fighter.willpower = (int) actor.stats.modifiedAttribute(2);
            fighter.agility = (int) actor.stats.modifiedAttribute(3);
            fighter.luck = (int) actor.stats.modifiedAttribute(7);
            fighter.skill = crea != null ? crea.combat : 0;
            fighter.sneakSkill = crea != null ? crea.stealth : 0;
            fighter.blockSkill = 0;
            fighter.armorRating = 0;
            fighter.hasShield = false;
        } else {
            EsmNpc npc = actor.npcRecord;
            boolean auto = npc == null || npc.autocalc;
            if (auto) {
                fighter.strength = 40;
                fighter.willpower = 40;
                fighter.agility = 40;
                fighter.luck = 40;
                fighter.blockSkill = 10;
            } else {
                fighter.strength = (int) actor.stats.modifiedAttribute(0);
                fighter.willpower = (int) actor.stats.modifiedAttribute(2);
                fighter.agility = (int) actor.stats.modifiedAttribute(3);
                fighter.luck = (int) actor.stats.modifiedAttribute(7);
                fighter.blockSkill = (int) actor.stats.modifiedSkill(CombatRules.SKILL_BLOCK);
                fighter.destructionSkill = (int) actor.stats.modifiedSkill(CombatRules.SKILL_DESTRUCTION);
                fighter.sneakSkill = (int) actor.stats.modifiedSkill(CombatRules.SKILL_SNEAK);
            }
            if (auto) {
                // Autocalc sneaking has no Java class table; the block fallback stands in.
                fighter.sneakSkill = 10;
            }
            fighter.skill = npcSkill(actor, auto);
            fighter.armorRating = actor.armorRating;
            fighter.hasShield = actor.hasShield;
        }
        if (DebugVars.balancedCombat) {
            fighter.strength += 10;
        }
        fighter.fatigueTerm = CombatRules.fatigueTerm(
            actor.vitals.fatigue, actor.vitals.baseFatigue);
        fighter.fatigueCurrent = actor.vitals.fatigue;
        fighter.fatigueMax = actor.vitals.baseFatigue;
        // OpenMW combat.cpp:320-341 @ f4bec41: effect magnitudes into hit chance.
        fighter.fortifyAttack = effectAggregate(actor.effects, MagicRules.EFFECT_FORTIFY_ATTACK);
        fighter.blind = effectAggregate(actor.effects, MagicRules.EFFECT_BLIND);
        fighter.chameleon = effectAggregate(actor.effects, MagicRules.EFFECT_CHAMELEON);
        fighter.invisibility = effectAggregate(actor.effects, MagicRules.EFFECT_INVISIBILITY);
        fighter.sanctuary = effectAggregate(actor.effects, MagicRules.EFFECT_SANCTUARY);
        fighter.resistNormalWeapons = effectAggregate(actor.effects, MagicRules.EFFECT_RESIST_NORMAL_WEAPONS);
        fighter.weaknessToNormalWeapons = effectAggregate(actor.effects, MagicRules.EFFECT_WEAKNESS_TO_NORMAL_WEAPONS);
        if (actor.weaponObj != null) {
            fighter.hasWeapon = true;
            fighter.weaponFlags = actor.weaponObj.weaponFlags;
            fighter.weaponEnchanted = actor.weaponObj.enchantId != null && !actor.weaponObj.enchantId.isEmpty();
        }
        return fighter;
    }

    /** Ranged attacker side: the snapshot with Marksman, its bow weight, and the draw as swing strength. */
    private CombatRules.Fighter rangedAttackerFighter(NpcActor actor, double draw) {
        CombatRules.Fighter fighter = snapshot(actor);
        fighter.skill = rangedSkill(actor);
        fighter.attackStrength = draw;
        fighter.weaponWeight = actor.rangedWeaponObj != null ? actor.rangedWeaponObj.weight : 0;
        if (actor.rangedWeaponObj != null) {
            fighter.hasWeapon = true;
            fighter.weaponFlags = actor.rangedWeaponObj.weaponFlags;
            fighter.weaponEnchanted = actor.rangedWeaponObj.enchantId != null
                && !actor.rangedWeaponObj.enchantId.isEmpty();
        }
        return fighter;
    }

    /** NPC Marksman skill for its bow or crossbow. Autocalc or missing records take the fallback. */
    private int rangedSkill(NpcActor actor) {
        if (actor.npcRecord == null || actor.npcRecord.autocalc) {
            return 20;
        }
        return (int) actor.stats.modifiedSkill(CombatRules.SKILL_MARKSMAN);
    }

    /** Attacker side: the snapshot at a full swing with its weapon weight. */
    private static CombatRules.Fighter attackerFighter(NpcActor actor) {
        CombatRules.Fighter fighter = snapshot(actor);
        fighter.attackStrength = 1.0;
        fighter.weaponWeight = actor.weaponObj != null ? actor.weaponObj.weight : 0;
        return fighter;
    }

    /** NPC weapon skill, or hand to hand unarmed. Autocalc records take the fallback row. */
    private static int npcSkill(NpcActor actor, boolean auto) {
        int idx = CombatRules.SKILL_HAND_TO_HAND;
        if (actor.weaponObj != null) {
            int weaponSkill = CombatRules.weaponSkillFor(actor.weaponObj.weaponType);
            if (weaponSkill >= 0) {
                idx = weaponSkill;
            }
        }
        if (auto || actor.npcRecord == null) {
            return idx == CombatRules.SKILL_HAND_TO_HAND ? 10 : 20;
        }
        return (int) actor.stats.modifiedSkill(idx);
    }

    static double actorReach(NpcActor actor) {
        if (actor.weaponObj != null) {
            float reach = actor.weaponObj.weaponReach;
            return CombatRules.meleeReach(true, reach > 0f ? reach : 1.0, !actor.creature);
        }
        return CombatRules.meleeReach(false, 0, !actor.creature);
    }

    /** Skeleton AABB half extents times per-axis scale, for hit contact (combat.cpp getDistanceToBounds inputs). */
    private static void computeHalfExtents(NpcActor actor, SceneNode root, float sx, float sy, float sz) {
        float[] box = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        CellSceneBuilder.absorbLocalBox(root, box, 0f, 0f, 0f);
        if (box[0] > box[3]) {
            return;
        }
        actor.halfX = (box[3] - box[0]) * 0.5f * sx;
        actor.halfY = (box[4] - box[1]) * 0.5f * sy;
        actor.halfZ = (box[5] - box[2]) * 0.5f * sz;
    }

    // actorutil.cpp:26-30 @ f4bec41: (canSwim and swimming) or flying.
    // Actors hold depth in water (batch next24 slice 4, XY-only
    // locomotion), so the medium is computed per frame; flight
    // reads the creature flag or levitation.
    private boolean actorCanMoveByZ(NpcActor actor) {
        boolean canSwim = !actor.creature
            || (actor.creaRecord != null && actor.creaRecord.canSwimFlag());
        float waterLevel = currentCell != null ? currentCell.waterLevel : -1f;
        boolean hasWater = currentCell != null && currentCell.hasWater;
        boolean swimming = canSwim
            && WaterRules.isSwimming(actor.tesPos[2], actor.halfZ, waterLevel, hasWater);
        return swimming
            || (actor.creature && actor.creaRecord != null && actor.creaRecord.flies())
            || effectAggregate(actor.effects, MagicRules.EFFECT_LEVITATE) > 0;
    }

    /**
     * Vertical angles and line of sight for an NPC swing
     * (combat.cpp:665-682 @ f4bec41), against the combat foe when
     * HostileTargetRules chose an actor, else the player.
     */
    private boolean swingContactOk(NpcActor actor) {
        NpcActor foe = actor.combatTarget;
        boolean foeIsPlayer = foe == null || foe.dead || foe.vitals.dead();
        float tx = foeIsPlayer ? playerX : foe.tesPos[0];
        float ty = foeIsPlayer ? playerY : foe.tesPos[1];
        float tz = foeIsPlayer ? playerZ : foe.tesPos[2];
        float tHalfZ = foeIsPlayer ? playerHalfZ : foe.halfZ;
        if (!actorCanMoveByZ(actor)) {
            float eyeZ = actor.tesPos[2] + actor.halfZ * 2f * 0.85f;
            if (!verticalContactOk(0f, actor.tesPos[0], actor.tesPos[1], eyeZ,
                    tx, ty, tz, tHalfZ)) {
                return false;
            }
        }
        return !BulletWorld.blockedSegment(actor.tesPos[0], actor.tesPos[2] + actor.halfZ * 1.9f,
            -actor.tesPos[1], tx, tz + tHalfZ * 1.9f, -ty);
    }

    /** Vertical half of getHitContact (combat.cpp:665-678 @ f4bec41). */
    private static boolean verticalContactOk(float verticalAngle, float eyeX, float eyeY, float eyeZ,
                                             float targetX, float targetY, float targetZ, float targetHalfZ) {
        float dx = targetX - eyeX;
        float dy = targetY - eyeY;
        float dz = targetZ - eyeZ;
        float feetLen = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float feetZ = feetLen > 0f ? dz / feetLen : 0f;
        float headDz = dz + targetHalfZ * 2f;
        float headLen = (float) Math.sqrt(dx * dx + dy * dy + headDz * headDz);
        float headZ = headLen > 0f ? headDz / headLen : 0f;
        return CombatRules.verticalAngleOk(verticalAngle, feetZ, headZ);
    }

    // OpenMW aicombat.cpp:663-679 @ f4bec41 (startAttackIfReady)
    // cooldown store: base delay plus the 0.to99 roll, charged at
    // swing start (aicombat.cpp:679 @ f4bec41). Reaction ticks step
    // it by the nominal 0.25s (combatStep).
    private double actorCooldown(NpcActor actor) {
        float base = actor.creature ? CombatRules.COMBAT_DELAY_CREATURE : CombatRules.COMBAT_DELAY_NPC;
        return CombatRules.aiAttackCooldownSeconds(base, combatRng.nextInt(100));
    }

    private double rangedCooldown(NpcActor actor) {
        float base = actor.creature ? CombatRules.COMBAT_DELAY_CREATURE : CombatRules.COMBAT_DELAY_NPC;
        return CombatRules.aiAttackCooldownSeconds(base, combatRng.nextInt(100));
    }

    /**
     * Combat gear off the inventory once at build: the first melee weapon, the
     * first bow or crossbow with its first matching ammo stack, the
     * first armor piece per slot for the rating, and the shield flag. The
     * visual equip picks stay separate; this reads through {@link EquipRules}.
     */
    /** One actor's concrete inventory after leveled entries are rolled. */
    private static final class ResolvedInventory {
        final List<String> ids;
        final Map<String, Integer> counts;

        ResolvedInventory(List<String> ids, Map<String, Integer> counts) {
            this.ids = ids;
            this.counts = counts;
        }
    }

    /**
     * Roll every leveled inventory entry of {@code npc} once (generic
     * town guards carry "Imperial Guard Random Weapon" and friends, not
     * a sword). Plain entries pass through; a list that rolls none drops
     * the entry. Counts follow the pick.
     */
    static ResolvedInventory resolveInventory(EsmNpc npc, EsmFile.LoadedCell cell, Random rng) {
        List<String> ids = new ArrayList<>();
        Map<String, Integer> counts = new HashMap<>();
        for (String itemId : npc.inventory) {
            if (itemId == null) {
                continue;
            }
            String key = itemId.toLowerCase(Locale.ROOT);
            Integer count = npc.inventoryCounts.get(key);
            int n = count == null ? 1 : Math.max(0, count);
            String concrete = key;
            if (cell.levi.containsKey(key)) {
                concrete = EsmLevi.pick(cell.levi, cell.objects, key, EsmLevc.PLAYER_LEVEL, rng);
                if (concrete == null) {
                    continue;
                }
            }
            ids.add(concrete);
            counts.merge(concrete, n, Integer::sum);
        }
        return new ResolvedInventory(ids, counts);
    }

    /**
     * Saved/planted merchant state by lowercase NPC id, consulted at
     * spawn after the template seed. Null (the integrator unwired
     * default) keeps every spawn on the template fill. The app owns
     * the source (its fallback merchant stores); this seam only asks.
     */
    private Function<String, MerchantSection.MerchantState> merchantRestorer;

    public void setMerchantRestorer(Function<String, MerchantSection.MerchantState> restorer) {
        this.merchantRestorer = restorer;
    }

    // OpenMW mwclass/npc.cpp:1268-1289 @ f4bec41 (readAdditionalState:
    // restore without the ESM fill) over :317-320,:420 (fill-once).
    private void restoreMerchantStore(NpcActor actor, EsmNpc npc, EsmFile.LoadedCell cell) {
        if (merchantRestorer == null || actor == null || actor.store == null
                || npc == null || npc.id == null || cell == null) {
            return;
        }
        MerchantSection.MerchantState restored =
                merchantRestorer.apply(npc.id.toLowerCase(Locale.ROOT));
        MerchantSection.seedOrRestore(actor.store, restored,
                id -> cell.objects.get(id), id -> cell.creatures.containsKey(id));
    }

    /**
     * Seed one actor store from the rolled template inventory.
     * OpenMW containerstore.cpp:720-730 @ f4bec41 (fillNonRandom:
     * the null-roll arm): resolveInventory already rolled leveled
     * entries once, so the rolled concrete ids fill without a second
     * roll; scripted items split one by one and zero counts skip
     * (containerstore.cpp:732-755 @ f4bec41). The fill owner is the
     * template id (containerstore.cpp:782 @ f4bec41 setOwner).
     */
    static void seedActorStore(ContainerStore store, ResolvedInventory inv, EsmNpc npc,
                               EsmFile.LoadedCell cell) {
        if (store == null || inv == null || cell == null) {
            return;
        }
        List<EsmObject.ContItem> items = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String itemId : inv.ids) {
            if (itemId == null) {
                continue;
            }
            String key = itemId.toLowerCase(Locale.ROOT);
            if (seen.add(key)) {
                Integer count = inv.counts.get(key);
                items.add(new EsmObject.ContItem(key, count == null ? 0 : count));
            }
        }
        ItemStoreFill.Resolver resolver = new ItemStoreFill.Resolver() {
            @Override
            public EsmObject resolve(String recordId) {
                return cell.objects.get(recordId);
            }

            @Override
            public EsmLevi levelledList(String recordId) {
                return cell.levi.get(recordId);
            }
        };
        ItemStoreFill.fillNonRandom(store, items, npc == null ? "" : npc.id, resolver,
            unit -> enchantMaxCharge(unit, cell));
    }

    /**
     * Respawn re-seed (Slice B completion): upstream discards the
     * actor's custom data on respawn ({@code setCustomData(nullptr)},
     * creature.cpp:866 / npc.cpp:1367 @ f4bec41), inventory store
     * included; the next store access re-fills from the template
     * (containerstore.cpp:709-718 fill). Java stores fill eagerly,
     * so the builder's respawn pass calls this: existing entries
     * zero out ({@code ContainerStore.clear}, the
     * containerstore.cpp:788-795 keep-the-entries clear), the
     * template re-rolls leveled entries and re-fills, and the
     * build-time gear caches ({@link #cacheNpcGear}) re-derive
     * from the fresh store. NPC only: creature builds never seed
     * a store ({@code buildCreature}), so a creature respawn has
     * no store surface here. Held/dressed visuals stay
     * build-owned (the wraps attached at build are not
     * re-dressed); merchant saved-store restore
     * ({@link #restoreMerchantStore}) is not re-applied -- the
     * template refill replaces it, as the discarded custom data
     * does upstream.
     */
    static void reseedActorStoreForRespawn(NpcActor actor, EsmFile.LoadedCell cell, Random rng) {
        if (actor == null || cell == null || actor.store == null || actor.creature
                || actor.npcRecord == null) {
            return;
        }
        actor.store.clear();
        actor.inventoryItems.clear();
        actor.weaponObj = null;
        actor.weaponUnit = null;
        actor.rangedWeaponObj = null;
        actor.rangedWeaponUnit = null;
        actor.selectedWeaponObj = null;
        actor.selectedWeaponUnit = null;
        actor.selectedItemId = "";
        actor.ammoItemId = "";
        actor.ammoObj = null;
        actor.ammoLeft = 0;
        actor.armorBySlot = Map.of();
        actor.armorRating = 0;
        actor.hasShield = false;
        ResolvedInventory inv = resolveInventory(actor.npcRecord, cell,
            rng == null ? new Random() : rng);
        seedActorStore(actor.store, inv, actor.npcRecord, cell);
        cacheNpcGear(actor, cell, inv);
        actor.storeSeeded = true;
    }

    /**
     * Worn-slot cache takes armor and clothing: corpse-loot sync (and
     * the store worn set) must see CLOT pieces, whose dressing hides
     * on take exactly like armor. Clothing adds no armor rating
     * (zero record rating) and wear skips non-ARMO pieces.
     */
    static boolean wornSlotRecorded(EsmObject obj, int slot) {
        return obj != null && slot >= 0 && ("ARMO".equals(obj.rec) || "CLOT".equals(obj.rec));
    }

    private static void cacheNpcGear(NpcActor actor, EsmFile.LoadedCell cell, ResolvedInventory inv) {
        Map<Integer, ItemUnit> armor = new HashMap<>();
        // Itemized inventory for AI ratings (aicombataction.cpp:162-249
        // @ f4bec41): every distinct record, thrown weapons included.
        java.util.LinkedHashSet<String> seenItems = new java.util.LinkedHashSet<>();
        for (String itemId : inv.ids) {
            if (itemId == null) {
                continue;
            }
            EsmObject obj = cell.objects.get(itemId.toLowerCase(Locale.ROOT));
            if (obj == null) {
                continue;
            }
            if (seenItems.add(itemId.toLowerCase(Locale.ROOT))) {
                actor.inventoryItems.add(obj);
            }
        }
        // Gear picks walk the seeded store in fill order: the first
        // melee weapon, the first bow or crossbow, and the first
        // armor entry per slot become the worn objects and units.
        for (ItemUnit entry : actor.store.liveEntries()) {
            EsmObject obj = entry.obj;
            if (obj == null) {
                continue;
            }
            int slot = EquipRules.slotFor(obj);
            if (slot == EquipRules.SLOT_CARRIED_RIGHT && actor.weaponObj == null
                && "WEAP".equals(obj.rec) && obj.weaponType >= 0 && obj.weaponType <= 8) {
                actor.weaponObj = obj;
                actor.weaponUnit = entry;
            }
            if (slot == EquipRules.SLOT_CARRIED_RIGHT && actor.rangedWeaponObj == null
                && "WEAP".equals(obj.rec) && CombatRules.isRangedWeaponType(obj.weaponType)) {
                actor.rangedWeaponObj = obj;
                actor.rangedWeaponUnit = entry;
            }
            if (wornSlotRecorded(obj, slot) && !armor.containsKey(slot)) {
                armor.put(slot, entry);
            }
        }
        if (actor.rangedWeaponObj != null) {
            int needType = CombatRules.ammoTypeFor(actor.rangedWeaponObj.weaponType);
            for (ItemUnit entry : actor.store.liveEntries()) {
                EsmObject obj = entry.obj;
                if (obj == null || !"WEAP".equals(obj.rec) || obj.weaponType != needType) {
                    continue;
                }
                actor.ammoItemId = entry.recordId;
                actor.ammoObj = obj;
                actor.ammoLeft = Math.max(0, actor.store.count(entry.recordId));
                break;
            }
        }
        actor.armorBySlot = armor;
        actor.armorRating = armorRatingFor(actor);
        ItemUnit shield = armor.get(EquipRules.SLOT_CARRIED_LEFT);
        actor.hasShield = shield != null && shield.obj != null
            && shield.obj.armorType == EsmObject.ARMO_SHIELD;
        syncActorWornUnits(actor);
    }

    /** New path query this frame, or false when the budget is spent. The actor tries again next frame. */
    private boolean navTake() {
        if (navBudget <= 0) {
            return false;
        }
        navBudget--;
        return true;
    }

    private static float actorRadius(NpcActor actor) {
        return 256f * Math.max(actor.sx, Math.max(actor.sy, actor.sz));
    }

    private static void placeActorBound(NpcActor actor) {
        float r = actorRadius(actor);
        actor.placed.boundAround(actor.tesPos[0], actor.tesPos[2], -actor.tesPos[1], r);
    }

    /** Scratch engine frustum for actor visibility; set from the camera each call. */
    private static final io.github.sosgames.engine.threed.Frustum ACTOR_FRUSTUM =
        new io.github.sosgames.engine.threed.Frustum();

    private static boolean actorInView(NpcActor actor, PerspectiveCamera cam) {
        if (cam == null) {
            return true;
        }
        ACTOR_FRUSTUM.set(cam.combined.val);
        return ACTOR_FRUSTUM.intersectsSphere(
            actor.tesPos[0], actor.tesPos[2], -actor.tesPos[1], actorRadius(actor));
    }

    /** Near people every frame. Mid range every other frame. Far people every third. */
    private boolean skinThisFrame(NpcActor actor, PerspectiveCamera cam, int index) {
        if (cam == null) {
            return true;
        }
        float dx = actor.tesPos[0] - cam.position.x;
        float dy = actor.tesPos[2] - cam.position.y;
        float dz = -actor.tesPos[1] - cam.position.z;
        float d2 = dx * dx + dy * dy + dz * dz;
        if (d2 < 2048f * 2048f) {
            return true;
        }
        if (d2 < 4096f * 4096f) {
            return ((frameIndex + index) & 1) == 0;
        }
        return (frameIndex + index) % 3 == 0;
    }

    /** Visible walkers every frame. Hidden walkers every third. Someone standing, every twelfth. */
    private boolean needsFloor(NpcActor actor, int index, boolean view) {
        if (actor.moving && view) {
            return true;
        }
        if (actor.moving) {
            return (frameIndex + index) % 3 == 0;
        }
        return (frameIndex + index) % 12 == 0;
    }

    private void beginWander(NpcActor actor, float[] spawn, float yaw, float sx, float sy, float sz, int distance,
        EsmFile.LoadedCell cell, boolean water) {
        actor.tesPos[0] = spawn[0];
        actor.tesPos[1] = spawn[1];
        actor.tesPos[2] = spawn[2];
        actor.spawnX = spawn[0];
        actor.spawnY = spawn[1];
        actor.spawnZ = spawn[2];
        actor.yaw = yaw;
        actor.sx = sx;
        actor.sy = sy;
        actor.sz = sz;
        actor.water = water;
        actor.wanderDistance = distance;
        actor.walking = false;
        actor.travelWalk = false;
        actor.travelSettled = false;
        actor.followHeld = false;
        actor.escortTight = false;
        actor.escortWait = false;
        actor.escortHeld = false;
        actor.activateHeld = false;
        actor.waypoints.clear();
        actor.graph = needsWalkGraph(actor, distance) && !water ? graphFor(cell, spawn) : PathgridGraph.NONE;
        actor.idleLeft = distance > 0 ? pause(0.5f, 1.5f) : 0f;
        armPackageTimer(actor);
    }

    /**
     * Drop the front package and walk whatever is now in front. A wander's
     * hours and a travel's arrival both call this.
     */
    private void completeActive(NpcActor actor, EsmFile.LoadedCell cell) {
        AiPackage.finishFront(actor.packages);
        int distance = activeDistance(actor);
        actor.wanderDistance = distance;
        actor.walking = false;
        actor.travelWalk = false;
        actor.travelSettled = false;
        actor.followHeld = false;
        actor.escortTight = false;
        actor.escortWait = false;
        actor.escortHeld = false;
        actor.activateHeld = false;
        actor.waypoints.clear();
        float[] spawn = new float[] { actor.spawnX, actor.spawnY, actor.spawnZ };
        actor.graph = needsWalkGraph(actor, distance) && !actor.water ? graphFor(cell, spawn) : PathgridGraph.NONE;
        actor.idleLeft = distance > 0 ? pause(0.5f, 1.5f) : 0f;
        armPackageTimer(actor);
    }

    private void armPackageTimer(NpcActor actor) {
        actor.badIdles = 0;
        actor.specialIdle = false;
        actor.idleChosen = false;
        actor.hoursLeft = 0f;
        if (!actor.packages.isEmpty()) {
            AiPackage front = actor.packages.get(0);
            if (front.kind == AiPackage.Kind.WANDER || front.kind == AiPackage.Kind.FOLLOW
                || front.kind == AiPackage.Kind.ESCORT) {
                actor.hoursLeft = front.duration;
            }
        }
    }

    private void spendHours(NpcActor actor, float hoursPassed, EsmFile.LoadedCell cell) {
        if (!actor.spentReady) {
            actor.seenSpent = hoursPassed;
            actor.spentReady = true;
            return;
        }
        float delta = hoursPassed - actor.seenSpent;
        actor.seenSpent = hoursPassed;
        if (delta < 0f) {
            return;
        }
        float[] unused = hourUnused;
        int guard = 0;
        boolean ended = false;
        while (delta > 0f && guard++ < 48) {
            if (actor.packages.isEmpty()) {
                break;
            }
            AiPackage front = actor.packages.get(0);
            if (front.kind != AiPackage.Kind.WANDER && front.kind != AiPackage.Kind.FOLLOW
                && front.kind != AiPackage.Kind.ESCORT) {
                break;
            }
            if ((front.kind == AiPackage.Kind.FOLLOW || front.kind == AiPackage.Kind.ESCORT)
                && AiPackage.followPaused(front.cellName, cell == null ? "" : cell.name)) {
                break;
            }
            int duration = front.duration;
            float left = AiPackage.spendWanderHours(duration, actor.hoursLeft, delta, unused);
            if (left >= 0f) {
                actor.hoursLeft = left;
                break;
            }
            String id = actor.placed.name == null ? "" : actor.placed.name;
            completeActive(actor, cell);
            ended = true;
            Gdx.app.log("JVM-MW", "package done id=" + id + " active=" + AiPackage.activeTag(actor.packages));
            delta = unused[0];
        }
        if (ended && !actor.walking) {
            playIdle(actor);
        }
    }

    /** The gesture reached its end, or idleDuration seconds when that knob is above 0. */
    /** True while a hit flinch clip still owns the pose. */
    static boolean hitPoseLocked(NpcActor actor) {
        return actor.hitClip && !idleFinished(actor);
    }

    private static boolean idleFinished(NpcActor actor) {
        if (actor.idle == null || actor.idle.time >= actor.idle.stopTime) {
            return true;
        }
        float cap = DebugVars.idleDuration;
        return cap > 0f && actor.idle.time >= actor.idle.startTime + cap;
    }

    /** While a front wander stands, roll idle2–idle9 once. He stays until that clip ends. */
    private void rollStandingIdle(NpcActor actor) {
        if (actor.walking || actor.moving || actor.specialIdle || actor.idleChosen) {
            return;
        }
        if (actor.packages.isEmpty() || actor.packages.get(0).kind != AiPackage.Kind.WANDER) {
            return;
        }
        int[] chances = actor.packages.get(0).idle;
        actor.idleChosen = true;
        for (int attempt = 0; attempt < 8; attempt++) {
            int idx = rollIdleIndex(chances);
            if (idx < 0) {
                actor.idleLeft = actor.wanderDistance <= 0 ? pause(1.2f, 2.5f) : pause(0.4f, 1.2f);
                return;
            }
            int bit = 1 << idx;
            if ((actor.badIdles & bit) != 0) {
                continue;
            }
            if (playGroup(actor, IDLE_GROUPS[idx], false)) {
                actor.specialIdle = true;
                actor.idleLeft = 0f;
                return;
            }
            actor.badIdles |= bit;
        }
        actor.idleLeft = pause(0.4f, 1.2f);
    }

    /** OpenMW getRandomIdle. -1 is the plain idle. fIdleChanceMultiplier is 0.75. */
    private int rollIdleIndex(int[] chances) {
        if (wanderRng.nextFloat() > IDLE_CHANCE_MULT) {
            return -1;
        }
        int best = -1;
        float maxRoll = 0f;
        for (int i = 0; i < chances.length && i < IDLE_GROUPS.length; i++) {
            float roll = wanderRng.nextFloat() * 100f;
            if (roll <= chances[i] && roll > maxRoll) {
                best = i;
                maxRoll = roll;
            }
        }
        return best;
    }

    private static void copyPackages(NpcActor actor, List<AiPackage> source) {
        actor.packages.clear();
        if (source == null) {
            return;
        }
        for (AiPackage pack : source) {
            actor.packages.add(pack.copy());
        }
    }

    /** Front wander distance, or 0 when the front row is anything else. */
    private static int activeDistance(NpcActor actor) {
        if (actor.packages.isEmpty()) {
            return 0;
        }
        AiPackage front = actor.packages.get(0);
        return front.kind == AiPackage.Kind.WANDER ? front.distance : 0;
    }

    private PathgridGraph graphFor(EsmFile.LoadedCell cell, float[] spawn) {
        if (cell == null) {
            return PathgridGraph.NONE;
        }
        long key;
        if (cell.interior) {
            key = 1L;
        } else {
            int gx = LandRecord.cellGrid(spawn[0]);
            int gy = LandRecord.cellGrid(spawn[1]);
            key = ((long) gx << 32) ^ (gy & 0xffffffffL);
        }
        return graphs.computeIfAbsent(key, k -> PathgridGraph.of(cell, spawn));
    }

    private void wander(NpcActor actor, float dt, float scale, EsmFile.LoadedCell cell) {
        if (frontTravel(actor)) {
            travel(actor, dt, scale, cell);
            return;
        }
        if (frontFollow(actor)) {
            follow(actor, dt, scale, cell);
            return;
        }
        if (frontEscort(actor)) {
            escort(actor, dt, scale, cell);
            return;
        }
        if (frontActivate(actor)) {
            activate(actor, dt, scale, cell);
            return;
        }
        if (actor.wanderDistance <= 0) {
            return;
        }
        actor.moving = false;
        actor.moved = 0f;
        float nodeCap = nodeRange(actor.wanderDistance);
        float roamCap = wanderRange(actor.wanderDistance);
        if (nodeCap <= WANDER_ARRIVE && roamCap <= WANDER_ARRIVE) {
            actor.walking = false;
            actor.waypoints.clear();
            return;
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        } else if (!actor.specialIdle && actor.idleChosen) {
            actor.idleLeft -= dt;
            if (actor.idleLeft <= 0f) {
                pickWanderDest(actor);
            }
        }
    }

    /** Front travel: walk to the point, then drop the package. A far point stays put. */
    private void travel(NpcActor actor, float dt, float scale, EsmFile.LoadedCell cell) {
        actor.moving = false;
        actor.moved = 0f;
        AiPackage dest = actor.packages.get(0);
        if (!AiPackage.travelInRange(dest.x, dest.y, dest.z,
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2])) {
            actor.walking = false;
            actor.travelWalk = false;
            actor.waypoints.clear();
            return;
        }
        if (actor.travelSettled) {
            if (travelAlreadyThere(actor)) {
                return;
            }
            actor.travelSettled = false;
        }
        if (!actor.walking) {
            if (travelAlreadyThere(actor)) {
                finishTravel(actor, cell);
                return;
            }
            armTravel(actor);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
            if (!actor.walking) {
                finishTravel(actor, cell);
            }
        }
    }

    /** Walk the current polyline. Wander and travel both use this. */
    private void stepPath(NpcActor actor, float dt, float scale) {
        float range2 = actor.destRange * actor.destRange;
        float remaining = walkClip(actor) * scale * dt;
        boolean turned = false;
        int hops = 0;
        while (actor.walking && remaining > 0.001f && hops++ < 16) {
            if (!actor.onGrid && !actor.travelWalk
                && outsideSpawn(actor, actor.destX, actor.destY, range2)) {
                // A carpet corner past the wander circle used to ask Detour again,
                // every frame, for every swimmer. Stand and wait instead.
                dropWalk(actor);
                break;
            }
            float dx = actor.destX - actor.tesPos[0];
            float dy = actor.destY - actor.tesPos[1];
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist <= WANDER_ARRIVE) {
                if (blockedBySlope(actor, actor.destX, actor.destY, dist)) {
                    dropWalk(actor);
                    break;
                }
                actor.tesPos[0] = actor.destX;
                actor.tesPos[1] = actor.destY;
                if (!actor.waypoints.isEmpty()) {
                    float[] next = actor.waypoints.remove(0);
                    if (!actor.onGrid && !actor.travelWalk
                        && outsideSpawn(actor, next[0], next[1], range2)) {
                        dropWalk(actor);
                        break;
                    }
                    actor.destX = next[0];
                    actor.destY = next[1];
                    continue;
                }
                beginStand(actor);
                break;
            }
            float want = (float) Math.atan2(dx, dy);
            float diff;
            if (!turned) {
                diff = turnToward(actor, want, dt);
                turned = true;
            } else {
                diff = wrapPi(want - actor.yaw);
            }
            if (Math.abs(diff) > WALK_ALIGN) {
                break;
            }
            float step = Math.min(remaining, dist);
            float nx = actor.tesPos[0] + (float) Math.sin(actor.yaw) * step;
            float ny = actor.tesPos[1] + (float) Math.cos(actor.yaw) * step;
            float ndx = actor.destX - nx;
            float ndy = actor.destY - ny;
            if (ndx * ndx + ndy * ndy >= dist * dist) {
                break;
            }
            // NPC-vs-NPC hull sweep (Batch AI): clip this step against
            // every other living actor hull already computed this cell
            // (ActorHullPairRules mirrors the upstream sweep + slide).
            if (actor.hull != null) {
                for (NpcActor other : actors) {
                    if (other == actor || other.hull == null || other.dead) {
                        continue;
                    }
                    float odx = other.tesPos[0] - actor.tesPos[0];
                    float ody = other.tesPos[1] - actor.tesPos[1];
                    float reach = Math.max(actor.hull.radius(), Math.max(actor.hull.halfX(), actor.hull.halfY()))
                        + Math.max(other.hull.radius(), Math.max(other.hull.halfX(), other.hull.halfY()))
                        + (float) Math.hypot(actor.hull.centerX(), actor.hull.centerY())
                        + (float) Math.hypot(other.hull.centerX(), other.hull.centerY())
                        + step;
                    if (odx * odx + ody * ody > reach * reach) {
                        continue;
                    }
                    io.github.jvmmw.actor.ActorHullPairRules.ResolvedMove rm =
                        io.github.jvmmw.actor.ActorHullPairRules.resolveMove(
                            actor.hull, actor.tesPos[0], actor.tesPos[1], nx, ny,
                            actor.tesPos[2], other.hull, other.tesPos[0], other.tesPos[1],
                            other.tesPos[2]);
                    nx = rm.x();
                    ny = rm.y();
                }
            }
            // Slope/step guard: stickLand would snap the actor up any
            // face the floor ray finds (canton walls read as climbable
            // ramps). Block steps whose rise beats both the step
            // height and the max gradient, and cancel the walk so
            // the package re-arms instead of pressing the wall.
            float movedDist = (float) Math.hypot(nx - actor.tesPos[0], ny - actor.tesPos[1]);
            if (blockedBySlope(actor, nx, ny, movedDist)) {
                // Slide along the contour: try the step's x-only and
                // y-only parts so a ledge-spawned actor can edge along
                // a steep face to a ramp or stair instead of giving up
                // the walk at the first steep rise.
                float sx = nx - actor.tesPos[0];
                float sy = ny - actor.tesPos[1];
                boolean slid = false;
                if (sx != 0f && !blockedBySlope(actor, actor.tesPos[0] + sx, actor.tesPos[1], Math.abs(sx))) {
                    actor.tesPos[0] += sx;
                    remaining -= Math.abs(sx);
                    actor.moved += Math.abs(sx);
                    slid = true;
                } else if (sy != 0f && !blockedBySlope(actor, actor.tesPos[0], actor.tesPos[1] + sy, Math.abs(sy))) {
                    actor.tesPos[1] += sy;
                    remaining -= Math.abs(sy);
                    actor.moved += Math.abs(sy);
                    slid = true;
                }
                if (slid) {
                    actor.moving = true;
                    continue;
                }
                dropWalk(actor);
                break;
            }
            actor.tesPos[0] = nx;
            actor.tesPos[1] = ny;
            remaining -= step;
            actor.moved += step;
            actor.moving = true;
        }
    }

    private void finishTravel(NpcActor actor, EsmFile.LoadedCell cell) {
        String id = actor.placed.name == null ? "" : actor.placed.name;
        completeActive(actor, cell);
        Gdx.app.log("JVM-MW", "package done id=" + id + " active=" + AiPackage.activeTag(actor.packages));
        if (!actor.walking) {
            playIdle(actor);
        }
        actor.travelSettled = frontTravel(actor) && travelAlreadyThere(actor);
    }

    /** Front follow: walk toward the named actor, and stand once close. */
    private void follow(NpcActor actor, float dt, float scale, EsmFile.LoadedCell cell) {
        actor.moving = false;
        actor.moved = 0f;
        AiPackage pack = actor.packages.get(0);
        String here = cell == null ? "" : cell.name;
        if (AiPackage.followPaused(pack.cellName, here)) {
            if (actor.walking) {
                beginStand(actor);
            }
            return;
        }
        NpcActor target = findFollowTarget(actor, pack.targetId);
        if (target == null) {
            if (!actor.followHeld) {
                finishTravel(actor, cell);
                if (frontFollow(actor) && findFollowTarget(actor, actor.packages.get(0).targetId) == null) {
                    actor.followHeld = true;
                }
            }
            return;
        }
        actor.followHeld = false;
        float dx = target.tesPos[0] - actor.tesPos[0];
        float dy = target.tesPos[1] - actor.tesPos[1];
        float near = AiPackage.FOLLOW_NEAR;
        if (dx * dx + dy * dy <= near * near) {
            if (actor.walking) {
                beginStand(actor);
            }
            turnToward(actor, (float) Math.atan2(dx, dy), dt);
            return;
        }
        float adx = target.tesPos[0] - actor.followAimX;
        float ady = target.tesPos[1] - actor.followAimY;
        if (!actor.walking || adx * adx + ady * ady > 128f * 128f) {
            actor.followAimX = target.tesPos[0];
            actor.followAimY = target.tesPos[1];
            armWalkTo(actor, target.tesPos[0], target.tesPos[1], target.tesPos[2]);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
    }

    /** Another placed actor with this id. Not this one. */
    private NpcActor findFollowTarget(NpcActor self, String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        NpcActor best = null;
        float bestD = Float.POSITIVE_INFINITY;
        for (NpcActor other : actors) {
            if (other == self || other.placed.name == null || !other.placed.name.equalsIgnoreCase(id)) {
                continue;
            }
            float dx = other.tesPos[0] - self.tesPos[0];
            float dy = other.tesPos[1] - self.tesPos[1];
            float d = dx * dx + dy * dy;
            if (d < bestD) {
                bestD = d;
                best = other;
            }
        }
        return best;
    }

    /** Front escort: lead the follower to the point. Wait when they lag. */
    private void escort(NpcActor actor, float dt, float scale, EsmFile.LoadedCell cell) {
        actor.moving = false;
        actor.moved = 0f;
        AiPackage pack = actor.packages.get(0);
        String here = cell == null ? "" : cell.name;
        if (AiPackage.followPaused(pack.cellName, here)) {
            if (actor.walking) {
                beginStand(actor);
            }
            return;
        }
        if (!followerAt(actor, pack, followerPos)) {
            waitForFollower(actor);
            return;
        }
        float dx = actor.tesPos[0] - followerPos[0];
        float dy = actor.tesPos[1] - followerPos[1];
        float dz = actor.tesPos[2] - followerPos[2];
        float limit = actor.escortTight ? AiPackage.ESCORT_RESUME : AiPackage.ESCORT_LAG;
        if (dx * dx + dy * dy + dz * dz > limit * limit) {
            actor.escortTight = true;
            waitForFollower(actor);
            return;
        }
        actor.escortTight = false;
        actor.escortWait = false;
        if (AiPackage.escortNowhere(pack.x, pack.y, pack.z)) {
            if (!actor.escortHeld) {
                finishTravel(actor, cell);
                if (frontEscort(actor) && AiPackage.escortNowhere(
                    actor.packages.get(0).x, actor.packages.get(0).y, actor.packages.get(0).z)) {
                    actor.escortHeld = true;
                }
            }
            return;
        }
        float ddx = pack.x - actor.tesPos[0];
        float ddy = pack.y - actor.tesPos[1];
        if (ddx * ddx + ddy * ddy <= WANDER_ARRIVE * WANDER_ARRIVE) {
            if (!actor.escortHeld) {
                finishTravel(actor, cell);
                if (frontEscort(actor)) {
                    AiPackage next = actor.packages.get(0);
                    float nx = next.x - actor.tesPos[0];
                    float ny = next.y - actor.tesPos[1];
                    if (!AiPackage.escortNowhere(next.x, next.y, next.z)
                        && nx * nx + ny * ny <= WANDER_ARRIVE * WANDER_ARRIVE) {
                        actor.escortHeld = true;
                    }
                }
            }
            return;
        }
        actor.escortHeld = false;
        if (!actor.walking) {
            armWalkTo(actor, pack.x, pack.y, pack.z);
        }
        if (actor.walking) {
            stepPath(actor, dt, scale);
        }
    }

    /** idle3 while the follower is too far. Plain idle when that group is missing. */
    /**
     * Actor-safe activation seam, wired by the app to the builder's
     * activation. {@code activatorRef} is the acting actor (null = the
     * player shape) so trap touch lines can target the activator
     * (actiontrap.cpp:28-33 @ f4bec41).
     */
    public interface RefActivator {
        String activateRef(io.github.jvmmw.esm.CellRef ref,
                           io.github.jvmmw.esm.CellRef activatorRef);
    }

    private RefActivator refActivator;

    public void setRefActivator(RefActivator activator) {
        this.refActivator = activator;
    }

    /**
     * AiActivate (aiactivate.cpp:23-51 @ f4bec41): walk to the target
     * ref and activate it in range. The package ends only when the
     * target is gone (missing, disabled, or count zero). Decide runs
     * per package update and the seam fires on every in-range update:
     * upstream execute returns false after objectActivated
     * (aiactivate.cpp:44-50) and the Lua manager queues OnActivate
     * unconditionally (luamanagerimp.hpp:87-90 @ f4bec41), so a
     * standing actor re-activates each frame until the target goes.
     */
    private void activate(NpcActor actor, float dt, float scale, EsmFile.LoadedCell cell) {
        actor.moving = false;
        actor.moved = 0f;
        AiPackage dest = actor.packages.get(0);
        io.github.jvmmw.esm.CellRef target = resolveActivateTarget(actor, dest, cell);
        float maxDist = DoorSwing.maxActivateDistance(DebugVars.activateDist,
            cell.gmsts.get("imaxactivatedist"));
        float dx = 0f;
        float dy = 0f;
        float dz = 0f;
        if (target != null) {
            dx = target.pos[0] - actor.tesPos[0];
            dy = target.pos[1] - actor.tesPos[1];
            dz = target.pos[2] - actor.tesPos[2];
        }
        ActivatePackageRules.Decision decision = ActivatePackageRules.decide(
            target != null, target != null && target.enabled, target == null ? 0 : target.count,
            dx, dy, dz, maxDist);
        switch (decision) {
            case END_PACKAGE -> completeActive(actor, cell);
            case ACTIVATE -> {
                turnToward(actor, (float) Math.atan2(dx, dy), dt);
                if (refActivator != null) {
                    refActivator.activateRef(target, actor.cellRef);
                }
            }
            case APPROACH -> {
                if (!actor.walking) {
                    armWalkTo(actor, target.pos[0], target.pos[1], target.pos[2]);
                }
                if (actor.walking) {
                    stepPath(actor, dt, scale);
                }
            }
        }
    }

    /** Nearest live ref with the package target id in this cell, or null. */
    private static io.github.jvmmw.esm.CellRef resolveActivateTarget(
            NpcActor actor, AiPackage dest, EsmFile.LoadedCell cell) {
        if (dest == null || dest.targetId == null || dest.targetId.isEmpty()
                || cell == null || cell.refs == null) {
            return null;
        }
        io.github.jvmmw.esm.CellRef best = null;
        float bestD2 = Float.MAX_VALUE;
        for (io.github.jvmmw.esm.CellRef ref : cell.refs) {
            if (ref == null || ref.deleted || !dest.targetId.equalsIgnoreCase(ref.refId)) {
                continue;
            }
            float dx = ref.pos[0] - actor.tesPos[0];
            float dy = ref.pos[1] - actor.tesPos[1];
            float dz = ref.pos[2] - actor.tesPos[2];
            float d2 = dx * dx + dy * dy + dz * dz;
            if (d2 < bestD2) {
                bestD2 = d2;
                best = ref;
            }
        }
        return best;
    }

    private void waitForFollower(NpcActor actor) {
        if (actor.walking) {
            beginStand(actor);
        }
        if (actor.escortWait) {
            return;
        }
        actor.escortWait = true;
        actor.playingWalk = false;
        if (!playGroup(actor, "idle3", true)) {
            playIdle(actor);
        }
    }

    /** Follower feet. The id player is the camera, not a placed actor. */
    private boolean followerAt(NpcActor self, AiPackage pack, float[] out) {
        if (pack.targetId != null && pack.targetId.equalsIgnoreCase("player")) {
            if (!playerKnown) {
                return false;
            }
            out[0] = playerX;
            out[1] = playerY;
            out[2] = playerZ;
            return true;
        }
        NpcActor target = findFollowTarget(self, pack.targetId);
        if (target == null) {
            return false;
        }
        out[0] = target.tesPos[0];
        out[1] = target.tesPos[1];
        out[2] = target.tesPos[2];
        return true;
    }

    private static boolean needsWalkGraph(NpcActor actor, int distance) {
        return distance > 0 || frontTravel(actor) || frontFollow(actor) || frontEscort(actor)
            || frontActivate(actor);
    }

    /** Pathgrid to the travel point, else the carpet, else a straight line. */
    private void armTravel(NpcActor actor) {
        AiPackage dest = actor.packages.get(0);
        armWalkTo(actor, dest.x, dest.y, dest.z);
    }

    /** Pathgrid to a point, else the carpet, else a straight line. Not clipped to the wander radius. */
    private void armWalkTo(NpcActor actor, float x, float y, float z) {
        if (!navTake()) {
            return;
        }
        actor.travelWalk = true;
        if (!actor.water && actor.graph.usable()) {
            List<float[]> path = actor.graph.pathTo(
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2],
                x, y, z,
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2],
                Float.POSITIVE_INFINITY);
            if (!path.isEmpty()) {
                actor.destX = path.get(0)[0];
                actor.destY = path.get(0)[1];
                actor.waypoints.clear();
                for (int i = 1; i < path.size(); i++) {
                    actor.waypoints.add(path.get(i));
                }
                actor.walking = true;
                actor.onGrid = true;
                actor.destRange = AiPackage.TRAVEL_MAX;
                return;
            }
        }
        actor.destX = x;
        actor.destY = y;
        actor.destRange = AiPackage.TRAVEL_MAX;
        actor.onGrid = false;
        actor.walking = true;
        actor.waypoints.clear();
        followDetour(actor, x, y, z);
        float endX = actor.destX;
        float endY = actor.destY;
        if (!actor.waypoints.isEmpty()) {
            float[] last = actor.waypoints.get(actor.waypoints.size() - 1);
            endX = last[0];
            endY = last[1];
        }
        float edx = endX - x;
        float edy = endY - y;
        if (edx * edx + edy * edy > 1f) {
            actor.waypoints.add(new float[] { x, y, z });
        }
    }

    private static boolean frontTravel(NpcActor actor) {
        return !actor.packages.isEmpty() && actor.packages.get(0).kind == AiPackage.Kind.TRAVEL;
    }

    private static boolean frontFollow(NpcActor actor) {
        return !actor.packages.isEmpty() && actor.packages.get(0).kind == AiPackage.Kind.FOLLOW;
    }

    private static boolean frontEscort(NpcActor actor) {
        return !actor.packages.isEmpty() && actor.packages.get(0).kind == AiPackage.Kind.ESCORT;
    }

    private static boolean frontActivate(NpcActor actor) {
        return !actor.packages.isEmpty() && actor.packages.get(0).kind == AiPackage.Kind.ACTIVATE;
    }

    /** Close enough on the ground that the walk counts as arrived. */
    private static boolean travelAlreadyThere(NpcActor actor) {
        if (!frontTravel(actor)) {
            return false;
        }
        AiPackage dest = actor.packages.get(0);
        float dx = dest.x - actor.tesPos[0];
        float dy = dest.y - actor.tesPos[1];
        return dx * dx + dy * dy <= WANDER_ARRIVE * WANDER_ARRIVE;
    }

    /** Path finished. Stay put so a standing idle can play before the next walk. */
    private void beginStand(NpcActor actor) {
        actor.walking = false;
        actor.moving = false;
        actor.travelWalk = false;
        actor.waypoints.clear();
        actor.idleChosen = false;
        actor.idleLeft = 0f;
    }

    private void pickWanderDest(NpcActor actor) {
        if (!navTake()) {
            return;
        }
        if (pickPathgridDest(actor)) {
            return;
        }
        pickStraightDest(actor);
    }

    private boolean pickPathgridDest(NpcActor actor) {
        if (!actor.graph.usable()) {
            return false;
        }
        if (wanderRng.nextFloat() < GRID_FAR && tryFarGridDest(actor)) {
            return true;
        }
        float range = nodeRange(actor.wanderDistance);
        if (range <= WANDER_ARRIVE) {
            return false;
        }
        List<float[]> left = actor.graph.allowed(
            actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], range);
        if (left.size() <= 2) {
            return false;
        }
        float arrive2 = WANDER_ARRIVE * WANDER_ARRIVE;
        float far2 = range * 0.4f;
        far2 *= far2;
        farPool.clear();
        nearPool.clear();
        for (float[] dest : left) {
            float cdx = dest[0] - actor.tesPos[0];
            float cdy = dest[1] - actor.tesPos[1];
            float c2 = cdx * cdx + cdy * cdy;
            if (c2 <= arrive2 || occupied(actor, dest[0], dest[1])) {
                continue;
            }
            if (c2 >= far2) {
                farPool.add(dest);
            } else {
                nearPool.add(dest);
            }
        }
        return tryPathgridPool(actor, farPool, range) || tryPathgridPool(actor, nearPool, range);
    }

    private boolean tryFarGridDest(NpcActor actor) {
        List<float[]> all = actor.graph.componentOf(actor.tesPos[0], actor.tesPos[1], actor.tesPos[2]);
        if (all.size() <= 2) {
            return false;
        }
        float arrive2 = WANDER_ARRIVE * WANDER_ARRIVE;
        float max2 = 0f;
        for (float[] dest : all) {
            float dx = dest[0] - actor.tesPos[0];
            float dy = dest[1] - actor.tesPos[1];
            float c2 = dx * dx + dy * dy;
            if (c2 > max2) {
                max2 = c2;
            }
        }
        float far2 = max2 * 0.55f * 0.55f;
        farPool.clear();
        for (float[] dest : all) {
            float dx = dest[0] - actor.tesPos[0];
            float dy = dest[1] - actor.tesPos[1];
            float c2 = dx * dx + dy * dy;
            if (c2 <= arrive2 || occupied(actor, dest[0], dest[1])) {
                continue;
            }
            if (c2 >= far2) {
                farPool.add(dest);
            }
        }
        return tryPathgridPool(actor, farPool, Float.POSITIVE_INFINITY);
    }

    private boolean tryPathgridPool(NpcActor actor, List<float[]> pool, float range) {
        while (!pool.isEmpty()) {
            int pick = wanderRng.nextInt(pool.size());
            float[] dest = pool.remove(pick);
            List<float[]> path = actor.graph.pathTo(
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], dest[0], dest[1], dest[2],
                actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], range);
            if (path.isEmpty() || !pathFits(actor, path, range)) {
                continue;
            }
            if (occupied(actor, path.get(0)[0], path.get(0)[1])) {
                continue;
            }
            actor.destX = path.get(0)[0];
            actor.destY = path.get(0)[1];
            actor.waypoints.clear();
            for (int i = 1; i < path.size(); i++) {
                actor.waypoints.add(path.get(i));
            }
            actor.walking = true;
            actor.onGrid = true;
            actor.destRange = range;
            return true;
        }
        return false;
    }

    private static boolean pathFits(NpcActor actor, List<float[]> path, float range) {
        float range2 = range * range;
        for (float[] p : path) {
            float sdx = p[0] - actor.tesPos[0];
            float sdy = p[1] - actor.tesPos[1];
            if (sdx * sdx + sdy * sdy > range2) {
                return false;
            }
        }
        return true;
    }

    private boolean occupied(NpcActor self, float x, float y) {
        float r2 = WANDER_OCCUPY * WANDER_OCCUPY;
        for (NpcActor other : actors) {
            if (other == self || other.wanderDistance <= 0) {
                continue;
            }
            float dx = other.tesPos[0] - x;
            float dy = other.tesPos[1] - y;
            if (dx * dx + dy * dy <= r2) {
                return true;
            }
            if (other.walking) {
                float ex = other.destX - x;
                float ey = other.destY - y;
                if (ex * ex + ey * ey <= r2) {
                    return true;
                }
            }
        }
        return false;
    }

    private void pickStraightDest(NpcActor actor) {
        float range = wanderRange(actor.wanderDistance);
        if (range <= WANDER_ARRIVE) {
            actor.walking = false;
            return;
        }
        float arrive2 = WANDER_ARRIVE * WANDER_ARRIVE;
        actor.waypoints.clear();
        for (int n = 0; n < 8; n++) {
            float radius = (0.2f + wanderRng.nextFloat() * 0.8f) * range;
            float theta = wanderRng.nextFloat() * ((float) Math.PI * 2f);
            float destX = actor.spawnX + radius * (float) Math.cos(theta);
            float destY = actor.spawnY + radius * (float) Math.sin(theta);
            float dx = destX - actor.tesPos[0];
            float dy = destY - actor.tesPos[1];
            if (dx * dx + dy * dy <= arrive2 || occupied(actor, destX, destY)) {
                continue;
            }
            actor.destX = destX;
            actor.destY = destY;
            actor.destRange = range;
            actor.onGrid = false;
            actor.walking = true;
            followDetour(actor, destX, destY, actor.tesPos[2]);
            return;
        }
        actor.walking = false;
    }

    /** Carpet corner left the wander circle. Stop and wait, do not ask for another path. */
    private void dropWalk(NpcActor actor) {
        actor.waypoints.clear();
        actor.walking = false;
        actor.moving = false;
        actor.idleChosen = false;
        actor.idleLeft = pause(2f, 3f);
    }

    private static boolean outsideSpawn(NpcActor actor, float x, float y, float range2) {
        float dx = x - actor.spawnX;
        float dy = y - actor.spawnY;
        return dx * dx + dy * dy > range2;
    }

    private void followDetour(NpcActor actor, float destX, float destY, float destZ) {
        float straightX = actor.destX;
        float straightY = actor.destY;
        boolean limit = !actor.travelWalk;
        float range2 = actor.destRange * actor.destRange;
        List<float[]> path = NavmeshQuery.wanderPath(
            navWorld, actor.tesPos[0], actor.tesPos[1], actor.tesPos[2], destX, destY, destZ);
        if (path.size() < 2) {
            return;
        }
        float arrive2 = WANDER_ARRIVE * WANDER_ARRIVE;
        int i = 0;
        while (i < path.size()) {
            float dx = path.get(i)[0] - actor.tesPos[0];
            float dy = path.get(i)[1] - actor.tesPos[1];
            if (dx * dx + dy * dy > arrive2) {
                break;
            }
            i++;
        }
        if (i >= path.size()) {
            return;
        }
        actor.destX = path.get(i)[0];
        actor.destY = path.get(i)[1];
        actor.waypoints.clear();
        for (int n = i + 1; n < path.size(); n++) {
            actor.waypoints.add(path.get(n));
        }
        if (!limit) {
            return;
        }
        if (outsideSpawn(actor, actor.destX, actor.destY, range2)) {
            actor.destX = straightX;
            actor.destY = straightY;
            actor.waypoints.clear();
            return;
        }
        for (float[] corner : actor.waypoints) {
            if (outsideSpawn(actor, corner[0], corner[1], range2)) {
                actor.destX = straightX;
                actor.destY = straightY;
                actor.waypoints.clear();
                return;
            }
        }
    }

    /** Remaining signed error after this frame's turn. */
    private static float turnToward(NpcActor actor, float want, float dt) {
        return turnToward(actor, want, dt, TURN_EPS);
    }

    private static float turnToward(NpcActor actor, float want, float dt, float eps) {
        float diff = wrapPi(want - actor.yaw);
        float abs = Math.abs(diff);
        if (abs <= eps) {
            actor.yaw = want;
            return 0f;
        }
        float limit = (float) Math.toRadians(DebugVars.wanderTurn) * dt;
        if (abs > limit) {
            actor.yaw += Math.signum(diff) * limit;
            actor.yaw = wrapPi(actor.yaw);
            return wrapPi(want - actor.yaw);
        }
        actor.yaw = want;
        return 0f;
    }

    private static float wrapPi(float a) {
        while (a > (float) Math.PI) {
            a -= (float) (Math.PI * 2);
        }
        while (a < (float) -Math.PI) {
            a += (float) (Math.PI * 2);
        }
        return a;
    }

    /**
     * Gated swim test for placement/speed (actorutil.cpp:26-30
     * @ f4bec41): canSwim flag plus geometric term. The animation
     * predicate ({@code actorSwimmingForAnim}) is deliberately ungated.
     */
    private boolean actorSwimmingCan(NpcActor actor) {
        boolean canSwim = !actor.creature
            || (actor.creaRecord != null && actor.creaRecord.canSwimFlag());
        float waterLevel = currentCell != null ? currentCell.waterLevel : -1f;
        boolean hasWater = currentCell != null && currentCell.hasWater;
        return canSwim && WaterRules.isSwimming(actor.tesPos[2], actor.halfZ, waterLevel, hasWater);
    }

    /**
     * Swim-aware placement (batch next24 slice 4): a swimming actor
     * holds its depth (upstream wander keeps spawn Z,
     * aiwander.cpp:424 @ f4bec41) with only the surface cap applied;
     * everyone else sticks to land as before.
     */
    private void placeActorOnFloor(NpcActor actor) {
        if (actorSwimmingCan(actor)) {
            float waterLevel = currentCell != null ? currentCell.waterLevel : -1f;
            boolean hasWater = currentCell != null && currentCell.hasWater;
            if (hasWater) {
                actor.tesPos[2] = Math.min(actor.tesPos[2],
                    SwimRules.swimLevelFeet(waterLevel, actor.halfZ));
            }
            return;
        }
        stickLand(actor);
    }

    /** Max ground rise a single movement step may climb over, in TES units (~0.5 m step-up). */
    private static final float SLOPE_STEP_HEIGHT = 35f;
    /** Max climbable gradient as rise/run (tan 55 degrees; canton walls and 80-degree faces exceed it). */
    private static final float SLOPE_MAX_TAN = 1.43f;

    /**
     * True when the floor at (nx, ny) rises from the actor's current
     * feet by more than a step height AND more than the max gradient
     * over the step that would reach it. Fails open (false) when no
     * floor is found, matching stickLand's NaN behavior.
     */
    private static boolean blockedBySlope(NpcActor actor, float nx, float ny, float stepDist) {
        if (!BulletWorld.readyAt(nx, ny)) {
            return false;
        }
        float floor = BulletWorld.hitY(nx, actor.tesPos[2] + STICK_LIFT, -ny);
        if (Float.isNaN(floor)) {
            return false;
        }
        float rise = floor - actor.tesPos[2];
        return rise > SLOPE_STEP_HEIGHT && rise > stepDist * SLOPE_MAX_TAN;
    }

    private static void stickLand(NpcActor actor) {
        if (!BulletWorld.readyAt(actor.tesPos[0], actor.tesPos[1])) {
            return;
        }
        float y = BulletWorld.hitY(actor.tesPos[0], actor.tesPos[2] + STICK_LIFT, -actor.tesPos[1]);
        if (Float.isNaN(y)) {
            return;
        }
        actor.tesPos[2] = y;
    }

    /** Near-player range for solid actor hulls, in TES units. */
    private static final float HULL_NEAR_RANGE = 1024f;

    /**
     * Solid actor hull sync (batch 16; actor.cpp:65-94 @ f4bec41):
     * a kinematic cylinder/box body near the player so the player
     * capsule and projectiles collide with actors. Placement and
     * stickLand are unchanged: floor rays keep masks hulls skip.
     */
    private void syncActorHull(NpcActor actor, EsmFile.LoadedCell cell, PerspectiveCamera cam) {
        if (actor == playerAvatar || actor.placed == null) {
            return;
        }
        float dx = actor.tesPos[0] - cam.position.x;
        float dz = -actor.tesPos[1] - cam.position.z;
        boolean near = dx * dx + dz * dz < HULL_NEAR_RANGE * HULL_NEAR_RANGE;
        if (!near || actor.dead) {
            if (actor.hullRegistered) {
                BulletWorld.removeActorHull(actor.placed);
                actor.hullRegistered = false;
            }
            return;
        }
        if (!actor.hullDone) {
            actor.hull = actorHullFor(actor, cell);
            actor.hullDone = true;
        }
        if (actor.hull == null) {
            return;
        }
        if (!actor.hullRegistered) {
            BulletWorld.putActorHull(actor.placed, actor.hull,
                actor.tesPos[0], actor.tesPos[2], -actor.tesPos[1]);
            actor.hullRegistered = true;
        } else {
            BulletWorld.syncActorHull(actor.placed,
                actor.tesPos[0], actor.tesPos[2], -actor.tesPos[1]);
        }
    }

    private io.github.jvmmw.actor.ActorHullRules.Hull actorHullFor(NpcActor actor, EsmFile.LoadedCell cell) {
        // Mesh extents first (upstream collision derivation); the
        // skeleton half extents already include mannequin scale.
        if (actor.creature) {
            io.github.jvmmw.nif.NifCollisionRules.CollisionBox cbox = collisionBoxOf(
                actor.creaRecord == null ? null : actor.creaRecord.model);
            if (cbox != null) {
                io.github.jvmmw.actor.ActorHullRules.Hull cmesh =
                    io.github.jvmmw.actor.ActorHullRules.fromMesh(
                        io.github.jvmmw.actor.ActorHullRules.Kind.CREATURE,
                        cbox.extents()[0], cbox.extents()[1], cbox.extents()[2],
                        cbox.center()[0], cbox.center()[1],
                        (actor.cellRef == null ? 1f : actor.cellRef.scale)
                            * (actor.creaRecord == null ? 1f : actor.creaRecord.scale), false);
                if (cmesh != null) {
                    return cmesh;
                }
            }
            io.github.jvmmw.actor.ActorHullRules.Hull mesh = io.github.jvmmw.actor.ActorHullRules.fromMesh(
                io.github.jvmmw.actor.ActorHullRules.Kind.CREATURE,
                actor.halfX, actor.halfY, actor.halfZ, 0f, 0f, 1f, false);
            if (mesh != null) {
                return mesh;
            }
            return io.github.jvmmw.actor.ActorHullRules.forCreature(actor.creaRecord,
                actor.cellRef == null ? 1f : actor.cellRef.scale, null, null);
        }
        EsmRace race = null;
        if (actor.npcRecord != null && actor.npcRecord.race != null && cell != null && cell.races != null) {
            race = cell.races.get(actor.npcRecord.race.toLowerCase(java.util.Locale.ROOT));
        }
        boolean beast = race != null && race.beast();
        io.github.jvmmw.nif.NifCollisionRules.CollisionBox nbox = collisionBoxOf(
            actor.npcRecord == null ? null : skeletonPath(actor.npcRecord, cell));
        if (nbox != null) {
            io.github.jvmmw.actor.ActorHullRules.Hull nmesh =
                io.github.jvmmw.actor.ActorHullRules.fromMesh(
                    io.github.jvmmw.actor.ActorHullRules.Kind.NPC,
                    nbox.extents()[0], nbox.extents()[1], nbox.extents()[2],
                    nbox.center()[0], nbox.center()[1],
                    actor.cellRef == null ? 1f : actor.cellRef.scale, beast);
            if (nmesh != null) {
                return nmesh;
            }
        }
        io.github.jvmmw.actor.ActorHullRules.Hull mesh = io.github.jvmmw.actor.ActorHullRules.fromMesh(
            io.github.jvmmw.actor.ActorHullRules.Kind.NPC,
            actor.halfX, actor.halfY, actor.halfZ, 0f, 0f, 1f, beast);
        if (mesh != null) {
            return mesh;
        }
        return io.github.jvmmw.actor.ActorHullRules.forNpc(actor.npcRecord, race,
            actor.cellRef == null ? 1f : actor.cellRef.scale);
    }

    /** Named Bounding Box collision box for a skeleton/model path, or null. */
    private io.github.jvmmw.nif.NifCollisionRules.CollisionBox collisionBoxOf(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        try {
            return io.github.jvmmw.nif.NifCollisionRules.resolveCollisionBox(
                GpuCache.nifFile(path));
        } catch (Exception e) {
            return null;
        }
    }

    private void syncWalkAnim(NpcActor actor) {
        boolean swimming = actorSwimmingForAnim(actor);
        if (actor.moving && actor.playingWalk && !actor.specialIdle
                && actor.idle != null && swimming != isSwimClip(actor.idle.group)) {
            // Swim state flipped mid-walk (entered or left water):
            // restart the walk clip from the matching swim-aware set
            // instead of running the stale land/swim clip until stop.
            for (String group : swimAwareGroups(swimming, true, false)) {
                if (playGroup(actor, group)) {
                    break;
                }
            }
        }
        if (actor.moving && !actor.playingWalk && !actor.specialIdle) {
            if (actor.noWalk) {
                return;
            }
            // Swim-aware candidates (character.cpp:658-666,697-701 @ f4bec41):
            // first success wins; noWalk latches only on full failure.
            boolean started = false;
            for (String group : swimAwareGroups(actorSwimmingForAnim(actor), true, false)) {
                if (playGroup(actor, group)) {
                    started = true;
                    break;
                }
            }
            if (started) {
                actor.playingWalk = true;
            } else {
                actor.noWalk = true;
            }
        } else if (!actor.walking && actor.playingWalk && !actor.specialIdle) {
            for (String group : swimAwareGroups(actorSwimmingForAnim(actor), false, false)) {
                if (playGroup(actor, group)) {
                    break;
                }
            }
            actor.playingWalk = false;
        }
        if (needsBaseClip(actor)) {
            // A one-shot ended with no base clip behind it (the movement
            // cancel below clears specialIdle without starting a clip).
            // Without this, the stale clip's time runs on into whatever
            // groups follow it in the file: the guard replays death,
            // knockdown, and swim poses seconds after one arrow hit.
            playIdle(actor);
        }
    }

    /**
     * True when the current clip is a finished one-shot (no loop window)
     * and no one-shot owns the pose anymore, so a base clip must take
     * over before the stale time runs into later groups.
     */
    /**
     * Swim-aware animation candidates in upstream fallback order
     * (character.cpp:2296-2329,2374-2388 @ f4bec41; batch next24
     * slice 2). Running is plumbed false at both call sites today.
     */
    private static boolean isSwimClip(String group) {
        return group != null && group.startsWith("swim");
    }

    static String[] swimAwareGroups(boolean swimming, boolean moving, boolean running) {
        if (swimming && moving && running) {
            return new String[] {"swimrunforward", "runforward", "walkforward", "idle"};
        }
        if (swimming && moving) {
            return new String[] {"swimwalkforward", "walkforward", "idle"};
        }
        if (swimming) {
            return new String[] {"idleswim", "idle"};
        }
        if (moving && running) {
            return new String[] {"runforward", "walkforward", "idle"};
        }
        if (moving) {
            return new String[] {"walkforward", "idle"};
        }
        return new String[] {"idle"};
    }

    /**
     * Geometric swim test for animation (worldimp.cpp:2100-2103
     * @ f4bec41, ungated); the player flag wins for the avatar.
     * Slice 4 placement keeps the canSwim gate separately.
     */
    private boolean actorSwimmingForAnim(NpcActor actor) {
        if (actor == playerAvatar) {
            return playerSwimming;
        }
        float waterLevel = currentCell != null ? currentCell.waterLevel : -1f;
        boolean hasWater = currentCell != null && currentCell.hasWater;
        return WaterRules.isSwimming(actor.tesPos[2], actor.halfZ, waterLevel, hasWater);
    }

    static boolean needsBaseClip(NpcActor actor) {
        return !actor.specialIdle && actor.idle != null && idleFinished(actor)
            && actor.idle.loopStop >= Float.MAX_VALUE / 2;
    }

    /**
     * Ground-speed scale for package movement: the OpenMW top speed
     * (MovementRules, npc.cpp:919-960 and creature.cpp:526-560
     * @ f4bec41) over the walk clip speed, times the debug wander
     * knob relative to its default 3.0. NPC encumbrance reads the
     * actor's inventory weight (actor.cpp:50-58 @ f4bec41); swimming
     * actors read the MovementRules swim branches (batch next24
     * slice 4, hold-depth placement only).
     */
    private float actorSpeedScale(NpcActor actor, boolean running) {
        float raw = actor.creature ? DebugVars.creaWanderSpeed : DebugVars.wanderSpeed;
        float knob = (raw > 0.01f ? raw : 0.01f) / 3.0f;
        float clip = walkClip(actor);
        if (clip <= 0f) {
            return knob;
        }
        float levitate = effectAggregate(actor.effects, MagicRules.EFFECT_LEVITATE);
        float swift = effectAggregate(actor.effects, MagicRules.EFFECT_SWIFT_SWIM);
        boolean paralyzed = effectAggregate(actor.effects, MagicRules.EFFECT_PARALYZE) > 0;
        float speedU;
        if (actor.creature) {
            EsmCreature crea = actor.creaRecord;
            int speedAttr = crea != null ? (int) actor.stats.modifiedAttribute(4) : 40;
            boolean canFly = crea != null && crea.flies();
            speedU = MovementRules.creatureMaxSpeed(movementGmsts, speedAttr, 0, 0f, canFly,
                actorSwimmingCan(actor),
                levitate, swift, running, paralyzed, false, actor.vitals.dead());
        } else {
            EsmNpc npc = actor.npcRecord;
            boolean auto = npc == null || npc.autocalc;
            int speedAttr = auto ? 40 : (int) actor.stats.modifiedAttribute(4);
            int athletics = auto ? 0 : (int) actor.stats.modifiedSkill(PlayerStats.SKILL_ATHLETICS);
            float enc = MovementRules.normalizedEncumbrance(actorEncumbranceWeight(actor),
                MovementRules.capacity(movementGmsts, (int) actor.stats.modifiedAttribute(CombatRules.ATTRIBUTE_STRENGTH)));
            // npc.cpp:956-957 @ f4bec41: werewolf run multiplier while the
            // draw state is Nothing.
            speedU = MovementRules.npcMaxSpeed(movementGmsts, speedAttr, athletics, enc, false, running,
                actorSwimmingCan(actor),
                levitate, swift, paralyzed, false, actor.vitals.dead(),
                actor.stats.isWerewolf(), actor.drawState == CombatRules.DRAW_NONE);
        }
        return speedU / clip * knob;
    }

    /**
     * Carried weight for the speed roll (actor.cpp:50-58, npc.cpp:
     * 1068-1073 @ f4bec41): inventory contents summed by record weight,
     * minus Feather plus Burden magnitudes, floored at zero; werewolf
     * form reads 0.
     */
    private float actorEncumbranceWeight(NpcActor actor) {
        if (actor.stats.isWerewolf()) {
            return 0f;
        }
        float weight = 0f;
        // OpenMW containerstore.cpp:860-883 @ f4bec41 (getWeight over the store).
        // Seeded actors only, as the rolled counts were before.
        if (actor.storeSeeded && actor.store != null) {
            weight = actor.store.getWeight();
        }
        float feather = effectAggregate(actor.effects, MagicRules.EFFECT_FEATHER);
        float burden = effectAggregate(actor.effects, MagicRules.EFFECT_BURDEN);
        return MovementRules.encumbrance(weight, feather, burden);
    }

    private float wanderScale(NpcActor actor) {
        return actorSpeedScale(actor, false);
    }

    private float runScale(NpcActor actor) {
        return actorSpeedScale(actor, true);
    }

    private static float wanderRange(int esmDistance) {
        return capRange(esmDistance, DebugVars.wanderRadius);
    }

    private static float nodeRange(int esmDistance) {
        return capRange(esmDistance, DebugVars.nodeWanderRadius);
    }

    private static float capRange(int esmDistance, float cap) {
        float range = esmDistance;
        if (cap > 0f) {
            range = Math.min(range, cap);
        }
        return Math.max(0f, range);
    }

    private float pause(float min, float extra) {
        float freq = DebugVars.wanderFrequency;
        if (freq < 0.01f) {
            freq = 0.01f;
        }
        return (min + wanderRng.nextFloat() * extra) / freq;
    }

    /**
     * Player skeleton mesh path for collision-extent reads (trap aim):
     * players have no placed CellRef, so the synthetic template rides
     * the same pickAvatarTemplate fallback buildPlayerAvatar uses.
     * Race height is NOT applied here (upstream npc.cpp:1139-1141
     * collision meshes exclude it; computeHalfExtents is the
     * rendering quantity and is not reused).
     */
    public static String playerSkeletonPath(EsmFile.LoadedCell cell, PlayerIdentity identity) {
        if (cell == null || identity == null) {
            return null;
        }
        EsmNpc template = syntheticPlayerTemplate(identity, pickAvatarTemplate(cell.npcs.values()));
        return template == null ? null : skeletonPath(template, cell);
    }

    public static String skeletonPath(EsmNpc npc, EsmFile.LoadedCell cell) {
        String def = defaultSkeletonPath(npc, cell);
        // Werewolf form ignores a custom record model (npcanimation.cpp:511 @ f4bec41).
        if (!npc.model.isEmpty() && !PlayerBodyRules.isWerewolfNpc(npc.race)) {
            String custom = TexturePaths.normalizeMeshPath(npc.model);
            if (!isDefaultSkeleton(custom)) {
                return TexturePaths.correctActorModelPath(custom, TestData::vfsExists);
            }
        }
        return def;
    }

    public static String defaultSkeletonPath(EsmNpc npc, EsmFile.LoadedCell cell) {
        // Werewolf form first (actorutil.cpp:12-13 @ f4bec41; wolfskin
        // meshes/wolf/skin.nif, settings-default.cfg:1111 @ f4bec41).
        if (PlayerBodyRules.isWerewolfNpc(npc.race)) {
            return TexturePaths.correctActorModelPath("meshes/wolf/skin.nif", TestData::vfsExists);
        }
        EsmRace race = cell.races.get(npc.race.toLowerCase(Locale.ROOT));
        boolean beast = race != null && race.beast();
        String base;
        if (beast) {
            base = "meshes/base_animkna.nif";
        } else if (npc.female()) {
            base = "meshes/base_anim_female.nif";
        } else {
            base = "meshes/base_anim.nif";
        }
        return TexturePaths.correctActorModelPath(base, TestData::vfsExists);
    }

    /** Skeleton and body meshes this NPC attaches. Used to prefetch only those files. */
    public static void addMeshPaths(EsmNpc npc, EsmFile.LoadedCell cell, java.util.Collection<String> out) {
        out.add(skeletonPath(npc, cell));
        boolean female = npc.female();
        EsmObject[] equipped = autoEquip(npc, cell);
        for (int[] slot : SLOT_LIST) {
            EsmObject item = equipped[slot[0]];
            if (item == null) {
                continue;
            }
            for (EsmPartRef ref : item.parts) {
                String bodyId = female && !ref.female.isEmpty() ? ref.female : ref.male;
                if (bodyId.isEmpty() && !ref.male.isEmpty()) {
                    bodyId = ref.male;
                }
                String model = bodyModel(cell, bodyId);
                if (!model.isEmpty()) {
                    out.add(model);
                }
            }
        }
        String head = bodyModel(cell, npc.head);
        String hair = bodyModel(cell, npc.hair);
        if (!head.isEmpty()) {
            out.add(head);
        }
        if (!hair.isEmpty()) {
            out.add(hair);
        }
        for (EsmBodyPart skin : racialSkin(npc, cell)) {
            if (skin != null && skin.model != null && !skin.model.isEmpty()) {
                out.add(TexturePaths.normalizeMeshPath(skin.model));
            }
        }
    }

    /**
     * Same crosshair pick as E. Puts an escort of the player in front, leading
     * 2048 units along the look. Returns the log line, or null when nobody is there.
     */
    public String commandEscort(Vector3 origin, Vector3 direction, EsmFile.LoadedCell cell) {
        if (cell == null) {
            return null;
        }
        NpcActor actor = closestHit(origin, direction,
            DoorSwing.maxActivateDistance(DebugVars.activateDist, cell.gmsts.get("imaxactivatedist")));
        if (actor == null) {
            return null;
        }
        float dx = direction.x;
        float dy = -direction.z;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.25f) {
            dx = (float) Math.sin(actor.yaw);
            dy = (float) Math.cos(actor.yaw);
        } else {
            dx /= len;
            dy /= len;
        }
        AiPackage escort = new AiPackage();
        escort.kind = AiPackage.Kind.ESCORT;
        escort.targetId = "player";
        escort.x = actor.tesPos[0] + dx * ESCORT_LEAD;
        escort.y = actor.tesPos[1] + dy * ESCORT_LEAD;
        escort.z = actor.tesPos[2];
        escort.duration = 0;
        escort.repeat = false;
        actor.packages.add(0, escort);
        actor.wanderDistance = 0;
        actor.walking = false;
        actor.travelWalk = false;
        actor.travelSettled = false;
        actor.followHeld = false;
        actor.escortTight = false;
        actor.escortWait = false;
        actor.escortHeld = false;
        actor.waypoints.clear();
        actor.graph = !actor.water ? graphFor(cell, actor.tesPos) : PathgridGraph.NONE;
        armPackageTimer(actor);
        String id = actor.placed.name == null ? "" : actor.placed.name;
        return "escort id=" + id + " dest=" + (int) escort.x + "," + (int) escort.y + "," + (int) escort.z;
    }

    /**
     * Closest NPC or creature within the door use range. Closer than a door,
     * chest, or item wins; a tie leaves those alone. The text is the package list.
     */
    public ActorPick nearestPackages(Vector3 origin, Vector3 direction, EsmFile.LoadedCell cell, float maxDist) {
        if (cell == null) {
            return null;
        }
        NpcActor actor = closestHit(origin, direction, maxDist);
        if (actor == null) {
            return null;
        }
        String id = actor.placed.name == null ? "" : actor.placed.name;
        String name = displayName(actor, cell);
        EsmNpc npc = actor.creature ? null : cell.npcs.get(id.toLowerCase(java.util.Locale.ROOT));
        ActorPick pick = new ActorPick(origin.dst(aimPoint), AiPackage.format(id, name, actor.packages), npc);
        pick.cellRef = actor.cellRef;
        // Batch-next21 slice 2: stamp the caption name beside the
        // ref stamp, falling back to the placed name when empty.
        pick.displayName = name.isEmpty() ? id : name;
        return pick;
    }

    /**
     * Clamps {@link #pickBox} (the mesh-union box just collected) to a
     * body capsule at the actor's tesPos. GPU-fed skin bounds are
     * bind-pose verts under animated bone worlds, so the union can
     * sprawl well past the body and the caption popped up before
     * the crosshair reached the actor; upstream picks the Bullet
     * capsule. An emptied clamp falls back to the capsule alone.
     */
    private static void clampBoxToCapsule(BoundingBox box, NpcActor actor) {
        float capR = 48f * Math.max(actor.sx, actor.sy);
        float capLoY = actor.tesPos[2] - 8f * actor.sz;
        float capHiY = actor.tesPos[2] + 190f * actor.sz;
        boolean downed = actor.dead
            || (actor.stats != null && actor.stats.getKnockedDown());
        if (downed) {
            // Lying body: cover the horizontal span from the feet
            // along the fall line instead of the standing column, so
            // rays aimed at the torso or head still pick the corpse.
            float cx = actor.tesPos[0] + (float) Math.sin(actor.yaw) * 45f * actor.sz;
            float cz = -actor.tesPos[1] - (float) Math.cos(actor.yaw) * 45f * actor.sz;
            float lieR = 115f * Math.max(actor.sx, actor.sy);
            capLoY = actor.tesPos[2] - 8f * actor.sz;
            capHiY = actor.tesPos[2] + 56f * actor.sz;
            if (box.isValid()) {
                box.min.x = Math.max(box.min.x, cx - lieR);
                box.max.x = Math.min(box.max.x, cx + lieR);
                box.min.y = Math.max(box.min.y, capLoY);
                box.max.y = Math.min(box.max.y, capHiY);
                box.min.z = Math.max(box.min.z, cz - lieR);
                box.max.z = Math.min(box.max.z, cz + lieR);
            }
            if (!box.isValid()) {
                box.set(new Vector3(cx - lieR, capLoY, cz - lieR),
                    new Vector3(cx + lieR, capHiY, cz + lieR));
            }
            return;
        }
        if (box.isValid()) {
            box.min.x = Math.max(box.min.x, actor.tesPos[0] - capR);
            box.max.x = Math.min(box.max.x, actor.tesPos[0] + capR);
            box.min.y = Math.max(box.min.y, capLoY);
            box.max.y = Math.min(box.max.y, capHiY);
            box.min.z = Math.max(box.min.z, -actor.tesPos[1] - capR);
            box.max.z = Math.min(box.max.z, -actor.tesPos[1] + capR);
        }
        if (!box.isValid()) {
            box.set(
                new Vector3(actor.tesPos[0] - capR, capLoY, -actor.tesPos[1] - capR),
                new Vector3(actor.tesPos[0] + capR, capHiY, -actor.tesPos[1] + capR));
        }
    }

    private void clampPickBoxToCapsule(NpcActor actor) {
        clampBoxToCapsule(pickBox, actor);
    }

    private NpcActor closestHit(Vector3 origin, Vector3 direction, float maxDist) {
        pickRay.set(origin, direction);
        NpcActor best = null;
        float bestDist = maxDist;
        for (NpcActor actor : actors) {
            if (actor.dead) {
                continue;
            }
            pickBox.inf();
            actor.placed.collectAabb(pickBox);
            clampPickBoxToCapsule(actor);
            if (!Intersector.intersectRayBounds(pickRay, pickBox, pickHit)) {
                continue;
            }
            float dist = origin.dst(pickHit);
            if (dist > bestDist) {
                continue;
            }
            best = actor;
            bestDist = dist;
            aimPoint.set(pickHit);
        }
        return best;
    }

    private static String displayName(NpcActor actor, EsmFile.LoadedCell cell) {
        String id = actor.placed.name == null ? "" : actor.placed.name;
        String key = id.toLowerCase(Locale.ROOT);
        if (actor.creature) {
            EsmCreature crea = cell.creatures.get(key);
            return crea == null || crea.name == null ? "" : crea.name;
        }
        EsmNpc npc = cell.npcs.get(key);
        return npc == null || npc.name == null ? "" : npc.name;
    }

    public static final class ActorPick {
        public final float dist;
        public final String text;
        /** The picked NPC record, or null for creatures. */
        public final EsmNpc npc;
        /** Retained placement identity for scripted activation; null when unknown. */
        public io.github.jvmmw.esm.CellRef cellRef;
        /**
         * Batch-next21 slice 2: caption name for the aim tooltip,
         * stamped at the pick site ({@link #displayName} with a
         * placed-name fallback). {@code text} stays the package
         * log, never the caption.
         */
        public String displayName = "";

        ActorPick(float dist, String text, EsmNpc npc) {
            this.dist = dist;
            this.text = text;
            this.npc = npc;
        }
    }

    public static String describe(EsmNpc npc, EsmFile.LoadedCell cell) {
        StringBuilder sb = new StringBuilder();
        sb.append("id=").append(npc.id)
            .append(" name=").append(npc.name)
            .append(" race=").append(npc.race)
            .append(" female=").append(npc.female())
            .append(" head=").append(npc.head)
            .append(" hair=").append(npc.hair)
            .append(" wander=").append(npc.wanderDistance)
            .append(" allowed=").append(countAllowed(cell, npc.id, npc.wanderDistance, false))
            .append('\n');
        sb.append("skeleton=").append(skeletonPath(npc, cell)).append('\n');
        EsmObject[] equipped = autoEquip(npc, cell);
        for (int[] slot : SLOT_LIST) {
            EsmObject item = equipped[slot[0]];
            if (item == null) {
                continue;
            }
            sb.append("slot=").append(slot[0]).append(' ').append(item.rec).append(' ').append(item.id);
            for (EsmPartRef part : item.parts) {
                String bodyId = npc.female() && !part.female.isEmpty() ? part.female : part.male;
            EsmBodyPart body = cell.bodies.get(bodyId.toLowerCase(Locale.ROOT));
            sb.append(" [").append(part.part).append(':').append(bodyId);
            if (body != null && !body.model.isEmpty()) {
                sb.append('=').append(body.model);
            }
            sb.append(']');
            }
            sb.append('\n');
        }
        sb.append("kf=").append(TexturePaths.nifToKf(skeletonPath(npc, cell))).append('\n');
        return sb.toString();
    }

    private static int countAllowed(EsmFile.LoadedCell cell, String id, int distance, boolean water) {
        if (cell == null || distance <= 0 || water) {
            return 0;
        }
        boolean[] active = cell.refActiveMask();
        for (int i = 0; i < cell.refs.size(); i++) {
            CellRef ref = cell.refs.get(i);
            if (!active[i] || ref.deleted || !id.equalsIgnoreCase(ref.refId)) {
                continue;
            }
            PathgridGraph graph = PathgridGraph.of(cell, ref.pos);
            return graph.allowed(ref.pos[0], ref.pos[1], ref.pos[2], nodeRange(distance)).size();
        }
        return 0;
    }

    public static String describeCreature(EsmCreature crea, EsmFile.LoadedCell cell) {
        String mesh = TexturePaths.normalizeMeshPath(crea.model);
        String corrected = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        boolean animated = !(corrected.equals(mesh) && mesh.endsWith(".nif"));
        StringBuilder sb = new StringBuilder();
        sb.append("id=").append(crea.id)
            .append(" name=").append(crea.name)
            .append(" model=").append(crea.model)
            .append('\n');
        sb.append("corrected=").append(corrected)
            .append(" animated=").append(animated)
            .append('\n');
        sb.append("flags=0x").append(Integer.toHexString(crea.flags))
            .append(" biped=").append(crea.bipedal())
            .append(" weapon=").append(crea.weapon())
            .append(" swims=").append(crea.swims())
            .append(" flies=").append(crea.flies())
            .append(" walks=").append(crea.walks())
            .append(" scale=").append(crea.scale)
            .append(" wander=").append(crea.wanderDistance)
            .append(" allowed=").append(countAllowed(cell, crea.id, crea.wanderDistance, crea.pureWater()))
            .append('\n');
        sb.append("kf=").append(TexturePaths.nifToKf(corrected)).append('\n');
        return sb.toString();
    }

    public static EsmObject[] autoEquip(EsmNpc npc, EsmFile.LoadedCell cell) {
        return autoEquipIds(resolveInventory(npc, cell, new Random()).ids, npc, cell);
    }

    private static EsmObject[] autoEquipIds(List<String> ids, EsmNpc npc, EsmFile.LoadedCell cell) {
        EsmObject[] slots = new EsmObject[SLOTS];
        int[] kind = new int[SLOTS];
        for (String itemId : ids) {
            EsmObject obj = cell.objects.get(itemId.toLowerCase(Locale.ROOT));
            if (obj == null) {
                continue;
            }
            int slot = slotFor(obj);
            if (slot < 0) {
                continue;
            }
            boolean armor = "ARMO".equals(obj.rec);
            if (armor) {
                if (kind[slot] == 0 || kind[slot] == 1) {
                    slots[slot] = obj;
                    kind[slot] = 2;
                }
            } else {
                if (kind[slot] == 0 || (kind[slot] == 1 && obj.value > slots[slot].value)) {
                    slots[slot] = obj;
                    kind[slot] = 1;
                }
            }
        }
        return slots;
    }

    private void addPartGroup(EsmNpc npc, EsmFile.LoadedCell cell, EsmObject item, int prio, int[] priority,
        SceneNode actor, Map<String, Matrix4> boneWorld, Map<String, SceneNode> boneNodes) throws Exception {
        addPartGroup(npc, cell, item, prio, priority, actor, boneWorld, boneNodes, false);
    }

    private void addPartGroup(EsmNpc npc, EsmFile.LoadedCell cell, EsmObject item, int prio, int[] priority,
        SceneNode actor, Map<String, Matrix4> boneWorld, Map<String, SceneNode> boneNodes,
        boolean firstPerson) throws Exception {
        boolean female = npc.female();
        for (EsmPartRef ref : item.parts) {
            if (ref.part < 0 || ref.part >= PRT_COUNT) {
                continue;
            }
            if (prio <= priority[ref.part]) {
                continue;
            }
            String bodyId = female && !ref.female.isEmpty() ? ref.female : ref.male;
            if (bodyId.isEmpty() && !ref.male.isEmpty()) {
                bodyId = ref.male;
            }
            if (firstPerson) {
                // OpenMW npcanimation.cpp:866-916 @ f4bec41: try the
                // ".1st" bodypart first; plain fallback is arm-only.
                bodyId = firstPersonWornCandidate(bodyId, ref.part, cell.bodies);
                if (bodyId == null) {
                    priority[ref.part] = prio;
                    continue;
                }
            }
            EsmBodyPart body = cell.bodies.get(bodyId.toLowerCase(Locale.ROOT));
            priority[ref.part] = prio;
            if (body == null || body.model.isEmpty()) {
                continue;
            }
            attachPart(ref.part, TexturePaths.normalizeMeshPath(body.model), actor, boneWorld, boneNodes);
        }
    }

    private SceneNode attachPart(int type, String mesh, SceneNode actor, Map<String, Matrix4> boneWorld,
        Map<String, SceneNode> boneNodes) throws Exception {
        return attachPart(type, mesh, PART_BONE[type], actor, boneWorld, boneNodes);
    }

    /** Attach under an explicit bone (FP weapon attach-bone override). */
    private SceneNode attachPart(int type, String mesh, String bone, SceneNode actor,
        Map<String, Matrix4> boneWorld, Map<String, SceneNode> boneNodes) throws Exception {
        if (mesh == null || mesh.isEmpty() || !TestData.vfsExists(mesh)) {
            return null;
        }
        // Upstream weapon attach (npcanimation.cpp:780-790 @ f4bec41): the
        // weapon-type bone (bow: Weapon Bone Left) replaces the Weapon
        // Bone fallback only when the live skeleton has that node. The FP
        // skeleton has no Weapon Bone Left, so bows fall back to Weapon Bone.
        String effBone = bone;
        if (type == PRT_WEAPON && !boneNodes.containsKey(bone.toLowerCase(Locale.ROOT))) {
            effBone = PART_BONE[type];
        }
        String filter = type == PRT_HAIR ? "hair" : effBone;
        PartNif part = partNif(mesh);
        if (part.builder.isSkeleton()) {
            part.builder.copyMatchingSkinned(filter, boneWorld, actor, ownedGpus);
            return null;
        }
        SceneNode attach = boneNodes.get(effBone.toLowerCase(Locale.ROOT));
        if (attach == null) {
            // Rigid part files (mod upper-arm meshes) carry no skin;
            // the PART_BONE filter names the geom, not the skeleton
            // node ("Right Upper Arm" vs node "Bip01 R UpperArm"), so
            // the direct lookup missed and the part never attached.
            for (Map.Entry<String, SceneNode> e : boneNodes.entrySet()) {
                if (NifSceneBuilder.boneNameMatchesFilter(e.getKey(), effBone)) {
                    attach = e.getValue();
                    break;
                }
            }
        }
        if (attach == null) {
            return null;
        }
        SceneNode clone = cloneTree(part.rigid);
        Vector3 offset = findBoneOffset(clone);
        stripBoneOffset(clone);
        boolean left = effBone.contains("Left");
        SceneNode wrap = new SceneNode();
        wrap.name = "attach:" + filter;
        wrap.local.idt();
        if (offset != null) {
            wrap.local.translate(offset.x, offset.y, offset.z);
        }
        if (left) {
            wrap.local.scale(-1f, 1f, 1f);
            markClockwise(clone);
        }
        wrap.addChild(clone);
        attach.addChild(wrap);
        return wrap;
    }

    /** Show the held bow/crossbow or the held melee weapon, whichever the stance needs. */
    private static void applyHeldStance(NpcActor actor) {
        if (actor.heldMeleeWrap != null) {
            actor.heldMeleeWrap.visible = !actor.heldRangedShown;
            actor.heldMeleeWrap.moved = true;
        }
        if (actor.heldRangedWrap != null) {
            actor.heldRangedWrap.visible = actor.heldRangedShown;
            actor.heldRangedWrap.moved = true;
        }
    }

    private static void setHeldStance(NpcActor actor, boolean ranged) {
        if (actor.heldRangedShown != ranged) {
            actor.heldRangedShown = ranged;
            applyHeldStance(actor);
        }
    }

    private static EsmBodyPart[] racialSkin(EsmNpc npc, EsmFile.LoadedCell cell) {
        return racialSkin(npc, cell, false);
    }

    /**
     * Whether a placed NPC record builds with the vampire head: its
     * known spells carry a permanent Vampirism grant (see
     * {@link PlayerBodyRules#isVampireNpc}, the build-time mirror of
     * the upstream Type_Vampire test at npcanimation.cpp:225-235
     * @ f4bec41). The player path reads live effect magnitudes
     * instead (see {@code buildAvatar}); a fresh NPC has no live
     * effects yet, so the record spells are the evidence. Fail-open:
     * no grant, no cell, or no record all keep the normal head.
     */
    private static boolean npcVampireHead(EsmNpc npc, EsmFile.LoadedCell cell) {
        if (npc == null || cell == null) {
            return false;
        }
        return PlayerBodyRules.isVampireNpc(npc.race, npc.spells, cell.spells);
    }

    /**
     * Vampire head mesh for the race and sex (npcanimation.cpp:63-78
     * @ f4bec41, getVampireHead): the vampire-flagged skin head part.
     * Empty when the race has none.
     */
    static String vampireHeadMesh(EsmFile.LoadedCell cell, EsmNpc npc) {
        if (cell == null || cell.bodies == null || npc == null) {
            return "";
        }
        boolean female = npc.female();
        for (EsmBodyPart part : cell.bodies.values()) {
            if (part == null || part.vampire == 0 || part.type != EsmBodyPart.MT_SKIN
                    || part.part != EsmBodyPart.MP_HEAD) {
                continue;
            }
            if (female != part.female()) {
                continue;
            }
            if (part.race.equalsIgnoreCase(npc.race)) {
                return bodyModel(cell, part.id);
            }
        }
        return "";
    }

    /**
     * Werewolf head mesh by bodypart id (npcanimation.cpp:468
     * @ f4bec41 rebuild names "WerewolfHead" while the werewolf
     * flag is set). Empty when the part is absent, so the caller
     * keeps the record head (fail-open, as {@link #vampireHeadMesh}).
     */
    static String werewolfHeadMesh(EsmFile.LoadedCell cell) {
        return werewolfPartMesh(cell, "werewolfhead");
    }

    /**
     * Werewolf hair mesh by bodypart id (npcanimation.cpp:469
     * @ f4bec41 names "WerewolfHair" the same way). Empty when the
     * part is absent, so the caller keeps the record hair.
     */
    static String werewolfHairMesh(EsmFile.LoadedCell cell) {
        return werewolfPartMesh(cell, "werewolfhair");
    }

    private static String werewolfPartMesh(EsmFile.LoadedCell cell, String partId) {
        if (cell == null || cell.bodies == null) {
            return "";
        }
        return bodyModel(cell, partId);
    }

    /**
     * Racial skins, optionally first-person: FP prefers
     * {@code firstPerson()} parts (npcanimation.cpp:673-683,
     * :1210-1253 @ f4bec41), arm parts fall back to the third-person
     * skin, and non-arm parts with no 1st variant are dropped.
     */
    static EsmBodyPart[] racialSkin(EsmNpc npc, EsmFile.LoadedCell cell, boolean firstPerson) {
        EsmBodyPart[] parts = new EsmBodyPart[PRT_COUNT];
        String race = npc.race.toLowerCase(Locale.ROOT);
        boolean female = npc.female();
        for (int pass = 0; pass < 2; pass++) {
            for (EsmBodyPart body : cell.bodies.values()) {
                if (body.notPlayable() || body.type != EsmBodyPart.MT_SKIN || body.vampire != 0) {
                    continue;
                }
                if (!body.race.toLowerCase(Locale.ROOT).equals(race)) {
                    continue;
                }
                boolean fpPart = body.firstPerson();
                if (!firstPerson && fpPart) {
                    continue;
                }
                if (firstPerson && pass == 0 && !fpPart) {
                    continue;
                }
                if (firstPerson && pass == 1 && fpPart) {
                    continue;
                }
                boolean sameGender = body.female() == female;
                if (!sameGender && !(female && !body.female())) {
                    continue;
                }
                for (int[] map : SKIN_MAP) {
                    if (map[0] != body.part) {
                        continue;
                    }
                    int prt = map[1];
                    if (firstPerson && pass == 1 && !isArmPart(prt)) {
                        continue;
                    }
                    if (parts[prt] == null || (sameGender && parts[prt].female() != female)) {
                        parts[prt] = body;
                    }
                }
            }
            if (!firstPerson) {
                break;
            }
        }
        return parts;
    }

    private static String bodyModel(EsmFile.LoadedCell cell, String id) {
        if (id == null || id.isEmpty()) {
            return "";
        }
        EsmBodyPart body = cell.bodies.get(id.toLowerCase(Locale.ROOT));
        if (body == null || body.model.isEmpty()) {
            return "";
        }
        return TexturePaths.normalizeMeshPath(body.model);
    }

    private static int slotFor(EsmObject obj) {
        if ("CLOT".equals(obj.rec)) {
            return switch (obj.clothType) {
                case EsmObject.CLOT_SHIRT -> SLOT_SHIRT;
                case EsmObject.CLOT_BELT -> -1;
                case EsmObject.CLOT_ROBE -> SLOT_ROBE;
                case EsmObject.CLOT_PANTS -> SLOT_PANTS;
                case EsmObject.CLOT_SHOES -> SLOT_BOOTS;
                case EsmObject.CLOT_LGLOVE -> SLOT_LEFT_GAUNTLET;
                case EsmObject.CLOT_RGLOVE -> SLOT_RIGHT_GAUNTLET;
                case EsmObject.CLOT_SKIRT -> SLOT_SKIRT;
                default -> -1;
            };
        }
        if ("ARMO".equals(obj.rec)) {
            return switch (obj.armorType) {
                case EsmObject.ARMO_HELMET -> SLOT_HELMET;
                case EsmObject.ARMO_CUIRASS -> SLOT_CUIRASS;
                case EsmObject.ARMO_LPAULDRON -> SLOT_LEFT_PAULDRON;
                case EsmObject.ARMO_RPAULDRON -> SLOT_RIGHT_PAULDRON;
                case EsmObject.ARMO_GREAVES -> SLOT_GREAVES;
                case EsmObject.ARMO_BOOTS -> SLOT_BOOTS;
                case EsmObject.ARMO_LGAUNTLET, EsmObject.ARMO_LBRACER -> SLOT_LEFT_GAUNTLET;
                case EsmObject.ARMO_RGAUNTLET, EsmObject.ARMO_RBRACER -> SLOT_RIGHT_GAUNTLET;
                case EsmObject.ARMO_SHIELD -> SLOT_SHIELD;
                default -> -1;
            };
        }
        return -1;
    }

    private static boolean isDefaultSkeleton(String path) {
        return path.equals("meshes/base_anim.nif") || path.equals("meshes/base_anim_female.nif")
            || path.equals("meshes/base_animkna.nif");
    }

    private void addAnimSource(NpcActor actor, String nifPath) throws Exception {
        String kfPath = TexturePaths.nifToKf(nifPath);
        if (!TestData.vfsExists(kfPath)) {
            return;
        }
        KfFile kf = kfs.get(kfPath);
        if (kf == null) {
            NifFile nif = GpuCache.nifFile(kfPath);
            kf = KfFile.load(nif, kfPath);
            kfs.put(kfPath, kf);
        }
        if (!kf.textKeys.isEmpty() && !kf.tracks.isEmpty()) {
            actor.sources.add(kf);
        }
    }

    private void playIdle(NpcActor actor) {
        for (String group : swimAwareGroups(actorSwimmingForAnim(actor), false, false)) {
            if (playGroup(actor, group)) {
                break;
            }
        }
        actor.playingWalk = false;
    }

    private boolean playGroup(NpcActor actor, String group) {
        return playGroup(actor, group, true);
    }

    private boolean playGroup(NpcActor actor, String group, boolean looping) {
        return playGroup(actor, group, "start", "stop", looping, false);
    }

    private boolean playGroup(NpcActor actor, String group, String startEvent, String stopEvent,
                              boolean looping, boolean segment) {
        return playGroupInternal(actor, group, startEvent, stopEvent, looping, segment, false);
    }

    private boolean playGroupInternal(NpcActor actor, String group, String startEvent, String stopEvent,
                              boolean looping, boolean segment, boolean hold) {
        KfFile chosen = null;
        KfFile.IdleLoop loop = null;
        if (actor.kf != null) {
            loop = hold ? actor.kf.playHold(group, startEvent, stopEvent)
                : segment ? actor.kf.playSegment(group, startEvent, stopEvent)
                : actor.kf.play(group, startEvent, stopEvent, looping);
            if (loop != null) {
                chosen = actor.kf;
            }
        }
        if (chosen == null) {
            for (int i = actor.sources.size() - 1; i >= 0; i--) {
                KfFile kf = actor.sources.get(i);
                if (kf == actor.kf) {
                    continue;
                }
                loop = hold ? kf.playHold(group, startEvent, stopEvent)
                    : segment ? kf.playSegment(group, startEvent, stopEvent)
                    : kf.play(group, startEvent, stopEvent, looping);
                if (loop != null) {
                    chosen = kf;
                    break;
                }
            }
        }
        if (chosen == null) {
            return false;
        }
        boolean hadPose = !actor.bindings.isEmpty();
        if (chosen != actor.kf || actor.bindings.isEmpty()) {
            actor.bindings.clear();
            actor.accumRoot = null;
            for (KfFile.BoneTrack track : chosen.tracks.values()) {
                String boneKey = track.bone.toLowerCase(Locale.ROOT);
                SceneNode node = actor.boneNodes.get(boneKey);
                if (node == null) {
                    Gdx.app.log("NpcMannequin", group + ": missing bone " + track.bone);
                    continue;
                }
                BoneBinding bind = new BoneBinding(node, track.controller, track.data);
                // Rest must be the bind pose captured at build, never the
                // current pose: a mid-pose capture poisons every track that
                // lacks a component (the "swimming guard" after a kf switch).
                Matrix4 restLocal = actor.restLocals.get(boneKey);
                bind.rest.set(restLocal != null ? restLocal : node.local);
                actor.bindings.add(bind);
            }
            actor.accumRoot = actor.boneNodes.get("bip01");
            if (actor.accumRoot == null) {
                actor.accumRoot = actor.boneNodes.get("root bone");
            }
        }
        if (hadPose) {
            for (BoneBinding bind : actor.bindings) {
                bind.blendFrom.set(bind.node.local);
            }
            actor.blendLeft = ANIM_BLEND;
        } else {
            actor.blendLeft = 0f;
        }
        actor.kf = chosen;
        actor.idle = loop;
        // Segment-begin burst (animation.cpp:943-951 @ f4bec41): a
        // sound key exactly at the segment start (e.g. bowshoot at
        // the release segment start) fires now; the advance window
        // (prev, now] excludes it afterwards, so no double-fire.
        if (actor.kf != null && loop != null) {
            for (String id : actor.kf.segmentSoundIds(loop.startTime, loop.startTime)) {
                playKfSound(id, actor);
            }
        }
        // Any new clip replaces a hit flinch; playHitAnim re-arms the
        // flag after its playOneShot succeeds.
        actor.hitClip = false;
        actor.walkClipSpeed = "walkforward".equals(group) || "swimwalkforward".equals(group)
            || "swimrunforward".equals(group) ? measureWalkClip(actor) : 0f;
        return true;
    }

    private float measureWalkClip(NpcActor actor) {
        if (actor.idle == null) {
            return 0f;
        }
        float span = actor.idle.loopStop - actor.idle.loopStart;
        if (span <= 0.001f) {
            return 0f;
        }
        for (BoneBinding bind : actor.bindings) {
            if (bind.node != actor.accumRoot || bind.data.translations.empty()) {
                continue;
            }
            bind.data.translations.interpVec3(actor.idle.loopStart, tmp);
            float x0 = tmp.x;
            float y0 = tmp.y;
            bind.data.translations.interpVec3(actor.idle.loopStop, tmp);
            float dx = tmp.x - x0;
            float dy = tmp.y - y0;
            float vel = (float) Math.sqrt(dx * dx + dy * dy) / span;
            return vel > 1f ? vel : 0f;
        }
        return 0f;
    }

    private static float walkClip(NpcActor actor) {
        return actor.walkClipSpeed > 1f ? actor.walkClipSpeed : WALK_CLIP_FALLBACK;
    }

    private static float walkAnimDt(NpcActor actor, float dt) {
        if (actor.swingAnimSpeed > 0f) {
            return dt * actor.swingAnimSpeed;
        }
        if (!actor.moving || dt < 1e-6f) {
            return dt;
        }
        float rate = actor.moved / (walkClip(actor) * dt);
        if (rate > WALK_ANIM_MAX) {
            rate = WALK_ANIM_MAX;
        }
        return dt * Math.max(0f, rate);
    }

    /**
     * GPU skinning gate: the single {@code jvmmw.debug.gpuSkinning}
     * flag (read live per pose by the renderer gate too; bone
     * buffers attach at load under the same flag).
     */
    static boolean gpuSkinningEnabled() {
        return DebugVars.gpuSkinning;
    }

    /**
     * Skin-to-skeleton matrix for one skin (upstream RigGeometry): inverse
     * of the bind chain world from the live skeleton root down to excluding
     * the skin's root bone (NiSkinInstance root). Null when the chain is
     * trivial (root bone at the top) or the inverse is near identity.
     */
    private Matrix4 computeSkinToSkel(MeshInstance skin, SceneNode liveSkeleton) {
        try {
            io.github.jvmmw.nif.NifRecord skinRec = skin.skinNif.get(skin.skinGeom.skin);
            if (!(skinRec instanceof io.github.jvmmw.nif.NiSkinInstance skinInst)) {
                return null;
            }
            Object rootRec = skin.skinNif.get(skinInst.root);
            if (!(rootRec instanceof io.github.jvmmw.nif.NifRecord rootRecord)) {
                return null;
            }
            Matrix4 chain = chainWorldAbove(liveSkeleton, rootRecord.nameKey(), new Matrix4());
            if (chain == null) {
                return null;
            }
            Matrix4 c = new Matrix4(chain).inv();
            Vector3 t = c.getTranslation(new Vector3());
            if (t.len() < 0.01f && Math.abs(c.val[0] - 1f) < 0.001f
                    && Math.abs(c.val[5] - 1f) < 0.001f && Math.abs(c.val[10] - 1f) < 0.001f) {
                return null;
            }
            return c;
        } catch (Exception ex) {
            return null;
        }
    }

    /** Parent-chain world above the named node (excluding it), or null when absent. */
    private Matrix4 chainWorldAbove(SceneNode node, String key, Matrix4 parentWorld) {
        if (!node.name.isEmpty() && node.nameKey().equals(key)) {
            return parentWorld;
        }
        Matrix4 world = new Matrix4(parentWorld).mul(node.local);
        for (SceneNode child : node.children) {
            Matrix4 found = chainWorldAbove(child, key, world);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void pose(NpcActor actor, float dt) {
        if (actor.idle == null) {
            return;
        }
        float animTime = actor.idle.time;
        float blend = 0f;
        if (actor.blendLeft > 0f) {
            actor.blendLeft = Math.max(0f, actor.blendLeft - dt);
            blend = 1f - actor.blendLeft / ANIM_BLEND;
        }
        for (BoneBinding bind : actor.bindings) {
            float time = bind.controller.sampleTime(animTime);
            bind.rest.getTranslation(tmp);
            bind.rest.getRotation(tmpQ, true);
            bind.rest.getScale(tmpS);
            NiKeyframeData data = bind.data;
            if (!data.rotations.empty()) {
                data.rotations.interpQuat(time, tmpQ);
            } else if (!data.xRot.empty() || !data.yRot.empty() || !data.zRot.empty()) {
                xyzQuat(data, time, tmpQ);
            }
            if (!data.translations.empty()) {
                data.translations.interpVec3(time, tmp);
            }
            if (!data.scales.empty()) {
                float sc = data.scales.interpFloat(time);
                tmpS.set(sc, sc, sc);
            }
            if (bind.node == actor.accumRoot) {
                tmp.x = 0f;
                tmp.y = 0f;
            }
            if (blend > 0f && blend < 1f) {
                bind.blendFrom.getTranslation(tmpFrom);
                bind.blendFrom.getRotation(tmpFromQ, true);
                tmpFrom.lerp(tmp, blend);
                tmpFromQ.slerp(tmpQ, blend);
                tmp.set(tmpFrom);
                tmpQ.set(tmpFromQ);
            }
            bind.node.local.set(tmp, tmpQ, tmpS);
        }
        actor.skeleton.updateWorld(id);
        collectWorlds(actor.skeleton, actor.boneWorld);
        PerfTrace.begin("update.skin");
        // GPU-fed skins skip the CPU blend/re-upload and carry final
        // bone matrices in MeshInstance.skinBones16 instead. Creature
        // skins attach the same bone buffers at build
        // (attachCreatureGpuSkinning); skins over the 64-bone cap or
        // with a bone missing this tick fail feedGpuSkinBones and take
        // the CPU branch below, creatures included. Throttling is
        // unchanged: callers gate pose() itself (update
        // skinThisFrame/actorInView, driveAvatar visible).
        boolean gpuFeed = gpuSkinningEnabled();
        for (MeshInstance skin : actor.skins) {
            if (gpuFeed && skin.feedGpuSkinBones(actor.boneWorld)) {
                continue;
            }
            skin.skinBones16 = null;
            skin.reskin(actor.boneWorld);
        }
        PerfTrace.end();
        // Rigids under bones (bare skin pieces, armor, held weapons) draw
        // through node worlds, but the skeleton pass above rooted them at
        // identity for skinning. Living actors got rescued by the cell
        // moved-pass; dead ones never refresh, so their rigid pieces sat
        // at the bind-pose origin and frustum-culled away. Restore true
        // worlds here, after skinning no longer needs the identity root.
        actor.placed.updateWorld(actor.placed.parent != null ? actor.placed.parent.world : id);
    }

    private void xyzQuat(NiKeyframeData data, float time, Quaternion out) {
        float x = data.xRot.empty() ? 0f : data.xRot.interpFloat(time);
        float y = data.yRot.empty() ? 0f : data.yRot.interpFloat(time);
        float z = data.zRot.empty() ? 0f : data.zRot.interpFloat(time);
        tmpQ2.setFromAxisRad(1, 0, 0, x);
        tmpQ3.setFromAxisRad(0, 1, 0, y);
        tmpQz.setFromAxisRad(0, 0, 1, z);
        switch (data.axisOrder) {
            case 1 -> out.set(tmpQ2).mul(tmpQz).mul(tmpQ3);
            case 2 -> out.set(tmpQ3).mul(tmpQz).mul(tmpQ2);
            case 3 -> out.set(tmpQ3).mul(tmpQ2).mul(tmpQz);
            case 4 -> out.set(tmpQz).mul(tmpQ2).mul(tmpQ3);
            case 5 -> out.set(tmpQz).mul(tmpQ3).mul(tmpQ2);
            default -> out.set(tmpQ2).mul(tmpQ3).mul(tmpQz);
        }
    }

    private static void collectSkins(SceneNode node, List<MeshInstance> skins) {
        for (MeshInstance inst : node.meshes) {
            if (inst.skinNif != null) {
                skins.add(inst);
            }
        }
        for (SceneNode child : node.children) {
            collectSkins(child, skins);
        }
    }

    private static void collectWorlds(SceneNode node, Map<String, Matrix4> world) {
        if (!node.name.isEmpty()) {
            String key = node.nameKey();
            Matrix4 m = world.get(key);
            if (m == null) {
                m = new Matrix4();
                world.put(key, m);
            }
            m.set(node.world);
        }
        for (int i = 0; i < node.children.size(); i++) {
            collectWorlds(node.children.get(i), world);
        }
    }

    private SceneNode skeleton(String vfs) throws Exception {
        return GpuCache.boneTemplate(vfs);
    }

    private PartNif partNif(String vfs) throws Exception {
        PartNif cached = parts.get(vfs);
        if (cached != null) {
            return cached;
        }
        NifSceneBuilder builder = GpuCache.nif(vfs);
        PartNif part = new PartNif(builder, builder.isSkeleton() ? null : GpuCache.meshTemplate(vfs));
        parts.put(vfs, part);
        return part;
    }

    private NifSceneBuilder loadNif(String vfs) throws Exception {
        return GpuCache.nif(vfs);
    }

    private static void collectBones(SceneNode node, Map<String, Matrix4> world, Map<String, SceneNode> nodes) {
        if (!node.name.isEmpty()) {
            String key = node.name.toLowerCase(Locale.ROOT);
            nodes.putIfAbsent(key, node);
            world.putIfAbsent(key, new Matrix4(node.world));
        }
        for (SceneNode child : node.children) {
            collectBones(child, world, nodes);
        }
    }

    private Vector3 findBoneOffset(SceneNode node) {
        if ("BoneOffset".equalsIgnoreCase(node.name)) {
            node.local.getTranslation(tmp);
            return tmp.cpy();
        }
        for (SceneNode child : node.children) {
            Vector3 found = findBoneOffset(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Zero every BoneOffset translation: attachPart re-applies the offset
     * once on its wrap node, so keeping it on the node itself applies it
     * twice. Removing only leaf BoneOffset nodes left double offsets on
     * parts whose geometry sits under the BoneOffset node (floating
     * gauntlets, flung bows); zeroing works for both shapes and keeps
     * any rotation/scale the node carries.
     */
    private static void stripBoneOffset(SceneNode node) {
        if ("BoneOffset".equalsIgnoreCase(node.name)) {
            node.local.setTranslation(0f, 0f, 0f);
        }
        for (SceneNode child : node.children) {
            stripBoneOffset(child);
        }
    }

    private static void markClockwise(SceneNode node) {
        for (MeshInstance inst : node.meshes) {
            inst.frontClockwise = true;
        }
        for (SceneNode child : node.children) {
            markClockwise(child);
        }
    }

    static SceneNode cloneTree(SceneNode src) {
        SceneNode n = new SceneNode();
        n.name = src.name;
        n.recordIndex = src.recordIndex;
        n.local.set(src.local);
        n.skipMeshes = src.skipMeshes;
        n.actor = src.actor;
        n.firstPerson = src.firstPerson;
        for (MeshInstance inst : src.meshes) {
            MeshInstance copy = new MeshInstance(inst.mesh);
            copy.frontClockwise = inst.frontClockwise;
            n.meshes.add(copy);
        }
        for (SceneNode child : src.children) {
            n.addChild(cloneTree(child));
        }
        return n;
    }

    private record PartNif(NifSceneBuilder builder, SceneNode rigid) {
    }

    static final class NpcActor {
        final SceneNode placed;
        /** Retained placement identity for scripted activation (interpretercontext.cpp:440-459 @ f4bec41). */
        io.github.jvmmw.esm.CellRef cellRef;
        io.github.jvmmw.actor.ActorVitals vitals = io.github.jvmmw.actor.ActorVitals.person();
        /** Attribute and skill pools, seeded from the record at spawn. */
        ActorStats stats = ActorStats.empty(true);
        final SceneNode skeleton;
        final Map<String, SceneNode> boneNodes;
        /** Pristine bind-pose locals per bone, captured before any pose runs. */
        final Map<String, Matrix4> restLocals = new HashMap<>();
        final List<KfFile> sources = new ArrayList<>();
        final List<BoneBinding> bindings = new ArrayList<>();
        final List<MeshInstance> skins = new ArrayList<>();
        final Map<String, Matrix4> boneWorld = new HashMap<>();
        KfFile kf;
        KfFile.IdleLoop idle;
        SceneNode accumRoot;
        final float[] tesPos = new float[3];
        float spawnX;
        float spawnY;
        float spawnZ;
        float destX;
        float destY;
        float destRange;
        boolean onGrid;
        float yaw;
        float sx = 1f;
        float sy = 1f;
        float sz = 1f;
        /** Body half extents for hit contact (skeleton AABB times scale). */
        float halfX = 30f;
        float halfY = 30f;
        float halfZ = 64f;
        /** Solid hull registration (batch 16): dims computed once, body near the player only. */
        io.github.jvmmw.actor.ActorHullRules.Hull hull;
        boolean hullDone;
        boolean hullRegistered;
        int wanderDistance;
        boolean water;
        boolean creature;
        /** Hours left on the front wander or follow. Duration 0 stays 0 and does not end. */
        float hoursLeft;
        float seenSpent;
        boolean spentReady;
        /** idle2–idle9 groups this kf does not have. */
        int badIdles;
        boolean specialIdle;
        /** A hit flinch clip currently owns the pose: set by playHitAnim,
         *  cleared by any other clip change. While it plays, fresh hits
         *  must not restart it and swings must not replace it. */
        boolean hitClip;
        /** KNOCKDOWN: the knockdown/knockout pose was already issued for the
         *  current down episode (or no such clip exists on this kf). Set on
         *  trigger, cleared in update once the timer runs out, so repeat
         *  hits extend the timer without restarting the fall. The update
         *  loop clears it to restart the pose while knockout holds
         *  (shouldRestartKnockoutPose, character.cpp:425-426 @ f4bec41). */
        boolean knockdownPose;
        /** Holding the full-draw bow pose between shots. */
        boolean bowHeld;
        /** This stand already rolled. A gesture keeps him still until the clip ends. */
        boolean idleChosen;
        /** This placement's package stack. A copy of the record, front row active. */
        final List<AiPackage> packages = new ArrayList<>();
        String refKey = "";
        float idleLeft;
        boolean walking;
        /** This path is a travel, so it is not clipped to the wander radius. */
        boolean travelWalk;
        /** Already standing on a travel that just repeated. Do not finish every frame. */
        boolean travelSettled;
        /** A follow whose target is not loaded. Do not finish every frame. */
        boolean followHeld;
        /** Follower lagged, so they must catch up to the shorter range. */
        boolean escortTight;
        /** Already playing the wait pose. */
        boolean escortWait;
        /** A repeating escort that already finished where they stand. */
        boolean escortHeld;
        /** A repeating activate whose target is gone. Do not finish every frame. */
        boolean activateHeld;
        /** Last point the follow path aimed at. */
        float followAimX;
        float followAimY;
        /** Combat: dead actors freeze (NPC) or sweep out (creature). Hostile chases the player. */
        boolean dead;
        /** CreatureStats.mTimeOfDeath: stamped by kill() on the first transition to dead (creaturestats.cpp:179-184 @ f4bec41); null while alive or unstamped. */
        io.github.jvmmw.save.CellRespawnState.Stamp timeOfDeath;
        boolean hostile;
        /** Non-player combat target (HostileTargetRules choice); null fights the player. */
        NpcActor combatTarget;
        /** Last non-player actor to land a hit here (hit-attempt retaliation). */
        NpcActor lastAttacker;
        /** The player's hits have landed here (retaliation tier input). */
        boolean playerStruckMe;
        /** This actor's strikes have resolved on the player (hit-attempt record for forced flee, aicombat.cpp:40-44,199-201 @ f4bec41). */
        boolean hitAttemptOnPlayer;
        /** Murdered by the player and reported (creaturestats.cpp:252-255 notifyMurder; OnMurder reads+clears). */
        boolean murdered;
        /** Guard arrest pursuit pending (actors.cpp:1154-1169 @ f4bec41): chase to dialogue, no strikes. */
        boolean arrestPending;
        /** Player hits absorbed as a follower before turning hostile (OpenMW friendlyHit, combat.cpp:712-733 @ f4bec41). */
        int friendlyHits;
        float attackCooldownLeft;
        float castCooldownLeft;
        /** Itemized inventory records for AI ratings (distinct spawn items). */
        final List<EsmObject> inventoryItems = new ArrayList<>();
        /** Draw state: CombatRules DRAW_NONE, DRAW_WEAPON, or DRAW_SPELL. */
        int drawState;
        /** Last prepareNextAction outcome (CombatRules ACTION kinds); -1 none yet. */
        int selectedActionKind = -1;
        EsmObject selectedWeaponObj;
        EsmObject selectedAmmoObj;
        String selectedSpellId = "";
        String selectedItemId = "";
        float selectedAntiFleeRating;
        float actionCooldownLeft;
        /** Seconds left of guaranteed closing after a blocked shot; ranged actors advance meanwhile. */
        float losBlockedLeft;
        /** Flee subset state (aicombat.cpp:363-467 @ f4bec41). */
        boolean fleeing;
        /** This flee episode entered forced (aicombat.cpp:199-225 @ f4bec41); ends when canFightNow passes again. */
        boolean fleeForced;
        float fleeTimer;
        /** This run heads for a picked pathgrid node until arrival (aicombat.cpp:448-465 @ f4bec41); blind runs re-pick every second. */
        boolean fleeToPathgrid;
        /** Combat-move strafe timer and sign (aicombat.cpp:533-643 @ f4bec41). */
        float combatMoveTimer;
        float combatMoveStrafe;
        /** Cached LOS with the 0.5s update timer (aicombat.cpp:350-361 @ f4bec41). */
        float losTimer;
        boolean losBlocked;
        /** Target the cached LOS verdict was raycast against; null = player. */
        NpcActor losTarget;
        /** Live spell and enchantment instances on this actor, ticked in update. */
        final List<EffectInstance> effects = new ArrayList<>();
        float combatAimX;
        float combatAimY;
        /** Last fired-at player chest in GL coords (OpenMW mLastTargetPos, storage init 0). */
        float lastAimX;
        float lastAimY;
        float lastAimZ;
        /** Lazily built corpse loot holder for a dead NPC. */
        ContainerOpen.Placed corpse;
        EsmNpc npcRecord;
        EsmCreature creaRecord;
        /** First melee weapon from the inventory, or null unarmed. Creatures never carry one. */
        EsmObject weaponObj;
        /** First bow or crossbow from the inventory, or null. NPC records only; creatures never shoot. */
        EsmObject rangedWeaponObj;
        /** Store entry behind {@link #weaponObj}: the exact unit wear writes. */
        ItemUnit weaponUnit;
        /** Store entry behind {@link #rangedWeaponObj}. */
        ItemUnit rangedWeaponUnit;
        /** Store entry behind the combat-selected weapon, moved to weaponUnit on equip. */
        ItemUnit selectedWeaponUnit;
        /** Attach wraps for the held melee and ranged meshes; the stance toggles which shows. */
        SceneNode heldMeleeWrap;
        SceneNode heldRangedWrap;
        boolean heldRangedShown;
        /** Matching ammo id (lowercase) and record, with units left to fire. */
        String ammoItemId = "";
        /**
         * Per-actor inventory store (inventory-style: equipped entries
         * never stack, inventorystore.cpp:547-565 @ f4bec41), seeded
         * once from the template inventory at build.
         */
        ContainerStore store = new ContainerStore(true);
        /**
         * Legacy pooled per-record instances, keyed by lowercase record
         * id. Fallback backing only: read or written when an object has
         * no store entry (see unitFor); the store is the backing for
         * every seeded actor.
         */
        final java.util.Map<String, ItemInstance> itemInstances = new java.util.HashMap<>();
        /** Awareness cache (creaturestats.hpp:87-88 @ f4bec41): one roll per observer, 5s timer. */
        float awarenessTimer;
        int awarenessRoll = -1;
        /** Engage scan timer (actor.hpp:77-78 @ f4bec41), created lazily with the combat rng. */
        DeviatingPeriodicTimer engageTimer;
        /** Proximity greeting decision (actors.cpp:532-569 @ f4bec41); null until first poll. */
        io.github.jvmmw.actor.DetectionRules.GreetingTracker greeting;
        /** AiCombat reaction timer (aitimer.hpp @ f4bec41), created lazily with the combat rng. */
        DeviatingPeriodicTimer reactionTimer;
        /** Rolled attack strength for the next swing (aicombat.cpp:659 @ f4bec41 mStrength). */
        float strengthTarget;
        /** Strength sampled at release (aicombat.cpp:686-695, character.cpp:1257 @ f4bec41). */
        float sampledStrength = 1f;
        /** Live melee swing timing (SwingTimingRules); null between swings. */
        SwingTimingRules swing;
        int swingAttackType;
        String swingGroup;
        EsmObject swingWeapon;
        float swingMinAttack = -1f;
        float swingMaxAttack = -1f;
        float swingHitTime = -1f;
        float swingFallbackRoll;
        /** Weapon-speed multiplier for the swing clip clock (character.cpp:1324, :1717 @ f4bec41); 0 = unscaled. */
        float swingAnimSpeed;
        /** Rolled inventory counts live on {@link #store}; unseeded actors fall back to the template counts. */
        boolean storeSeeded;
        /** Known spells, abilities, and spent powers (spells.cpp @ f4bec41). */
        Spells spells;
        EsmObject ammoObj;
        int ammoLeft;
        /** Worn armor and shield entries by equip slot; the unit is the worn object. */
        Map<Integer, ItemUnit> armorBySlot = Map.of();
        /** Dressing nodes per EquipRules slot, captured at build; a wear break hides its slot (refreshActorDressing). */
        final Map<Integer, List<SceneNode>> armorSlotNodes = new HashMap<>();
        /** Bind-pose bone worlds from build, for skin re-attach after a break. */
        Map<String, Matrix4> bindBoneWorld;

        /** PRT_* parts already showing the racial skin fallback (build or break refresh). */
        final Set<Integer> skinPartsShown = new HashSet<>();
        double armorRating;
        boolean hasShield;
        PathgridGraph graph = PathgridGraph.NONE;
        final List<float[]> waypoints = new ArrayList<>();
        boolean playingWalk;
        boolean moving;
        /** In the camera last frame. The frame they enter view is skinned immediately. */
        boolean wasInView;
        boolean noWalk;
        float moved;
        float walkClipSpeed;
        float blendLeft;

        NpcActor(SceneNode placed, SceneNode skeleton, Map<String, SceneNode> boneNodes) {
            this.placed = placed;
            this.skeleton = skeleton;
            this.boneNodes = boneNodes;
            for (Map.Entry<String, SceneNode> e : boneNodes.entrySet()) {
                restLocals.put(e.getKey(), new Matrix4(e.getValue().local));
            }
        }
    }

    private static final class BoneBinding {
        final SceneNode node;
        final Matrix4 rest = new Matrix4();
        final Matrix4 blendFrom = new Matrix4();
        final NiKeyframeController controller;
        final NiKeyframeData data;

        BoneBinding(SceneNode node, NiKeyframeController controller, NiKeyframeData data) {
            this.node = node;
            this.controller = controller;
            this.data = data;
        }
    }
}
