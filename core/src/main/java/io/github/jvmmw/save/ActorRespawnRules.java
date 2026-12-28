package io.github.jvmmw.save;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;

/**
 * Slice A (Batch BP finding): pure actor-respawn decisions, the
 * actor analogue of {@link ContainerRespawnRules}.
 *
 * <p>Upstream shape (@ f4bec41), verified in
 * {@code CellStore::respawn}
 * ({@code apps/openmw/mwworld/cellstore.cpp:1219-1279}): the
 * container pass inside the {@code iMonthsToRespawn} gate
 * ({@code :1223-1234}) is the <em>only</em> gated part. The actor
 * passes below it ({@code :1236-1254} for creatures and NPCs,
 * {@code :1249-1254} for creature leveled lists) run on every
 * {@code respawn()} call -- this class therefore takes <em>no</em>
 * cell stamp and <em>no</em> {@code iMonthsToRespawn}: the
 * per-actor clock is {@code CreatureStats::mTimeOfDeath}
 * (set on the first transition to dead,
 * {@code creaturestats.cpp:179-184} @ f4bec41) against the GMST
 * delays {@code fCorpseRespawnDelay} /
 * {@code fCorpseClearDelay} (vanilla 72h each,
 * {@code defaultgmsts.cpp:1666-1667} @ f4bec41).
 *
 * <p>Per actor, upstream runs {@code clearCorpse} then
 * {@code respawn} ({@code cellstore.cpp:1240-1241} creatures,
 * {@code :1246-1247} NPCs):
 *
 * <ul>
 * <li>{@code clearCorpse} ({@code cellstore.cpp:1146-1157}): a
 * dead, death-animation-finished, non-persistent actor whose
 * {@code timeOfDeath + fCorpseClearDelay <= now} is deleted.
 * Persistence is the record-header flag {@code ESM::FLAG_Persistent}
 * ({@code esmcommon.hpp:20} @ f4bec41; {@code npc.cpp:431-435},
 * {@code creature.cpp:615-619} @ f4bec41), carried on Java records
 * as {@code recordFlags} since this slice.</li>
 * <li>{@code Creature::respawn} ({@code creature.cpp:834-875} @
 * f4bec41) and {@code Npc::respawn} ({@code npc.cpp:1335-1376} @
 * f4bec41) are identical in shape: early-out when
 * {@code count > 0 && !dead} ({@code :837} / {@code :1338}) or
 * the death animation has not finished ({@code :840-841} /
 * {@code :1341-1342}); the delay is {@code fCorpseClearDelay}
 * at {@code count == 0}, else
 * {@code min(fCorpseRespawnDelay, fCorpseClearDelay)}
 * ({@code :848-849} / {@code :1349-1350}); a respawn-flagged
 * actor past the delay whose ref has a content file is reset
 * (count {@code 0 -> 1} at {@code :856-858} /
 * {@code :1357-1359}, custom data cleared, moved back to its
 * original pose). The flag bit differs per kind: NPC
 * {@code Respawn = 0x04} ({@code loadnpc.hpp:67} @ f4bec41),
 * creature {@code Respawn = 0x02} ({@code loadcrea.hpp:38} @
 * f4bec41).</li>
 * </ul>
 *
 * <p>Precedence note: upstream's literal order deletes via
 * {@code clearCorpse} before {@code respawn} is consulted, which
 * at equal vanilla delays (72h/72h) would delete a flagged actor
 * at the very instant it could respawn. This port instead lets a
 * due respawn win over a due clear for the same actor (the
 * {@code min(...)} delay at {@code creature.cpp:849} only makes
 * sense if respawn can fire first); an unflagged (or
 * content-file-less, or not-yet-respawn-due) actor still clears
 * when its clear delay passes. Slice B adds the two remaining
 * branches. The leveled-list branch
 * ({@code cellstore.cpp:1249-1254},
 * {@code creaturelevlist.cpp:72-100} @ f4bec41) flips
 * {@code mSpawn} on the marker's custom data when the spawned
 * creature is gone, its count hit 0, or it died past
 * {@code min(fCorpseRespawnDelay, fCorpseClearDelay)}; the moved-
 * here branch ({@code cellstore.cpp:1255-1277}) runs
 * {@code clearCorpse} only on moved-in actors (their respawn
 * already ran from the origin store via {@code getCurrentPtr},
 * {@code cellstore.cpp:470-476} @ f4bec41) and the leveled-list
 * respawn on moved-in lists. Java has no marker custom-data
 * store: {@code placeLevc} fuses marker and spawned creature
 * into one live actor (marker {@code CellRef}, concrete-creature
 * record), the converter captures no {@code SPAW}/{@code RESP}
 * leveled state ({@code creaturelevliststate.cpp:9-23} @
 * f4bec41), and respawn's fresh re-roll is placement-owned, so
 * {@link #decideLevList} models the {@code mSpawn} flip over the
 * fused actor's count/death state and the pass applies it as
 * remove-for-fresh-spawn (see {@link #isLevListSpawned}).
 *
 * <p>Fail-open throughout: a missing/invalid death stamp, an
 * invalid now-hour, or a not-dead actor with {@code count > 0}
 * decides {@link Decision#NONE}. The due test is upstream's
 * inclusive {@code timeOfDeath + delay <= now} -- unlike the
 * container gate's strict {@code >} ({@code cellstore.cpp:1225}
 * @ f4bec41, {@link ContainerRespawnRules}).
 *
 * <p>Integrator seam: {@code CellSceneBuilder.runActorRespawnPass}
 * applies these decisions to the live actors of the just-loaded
 * cell; the app supplies the two GMST delays and (via
 * {@code NpcMannequin.setDeathStampSupplier}, forwarded by
 * {@code CellSceneBuilder.setDeathStampSupplier}) the clock the
 * mannequin stamps {@code mTimeOfDeath} with at kill time. An
 * actor without a stamp is never due -- byte-identical to no
 * pass for that actor (the leveled count-0/missing spawns above
 * excepted: upstream decides those on no clock at all). Gate
 * nothing on {@link CellRespawnState}: the cell stamp gates
 * containers only. Slice B seam: the pass's moved-here overload
 * additionally takes the moved-in {@code frmr} set (from
 * {@code MovedRefBodies.forRefInCell} appearances) and a
 * respawn-reset hook; the existing seam passes neither, so
 * moved-in actors take the full decision -- the origin-loop
 * equivalent in Java's single-cell pass, upstream
 * {@code cellstore.cpp:1238-1248} via {@code getCurrentPtr}.
 */
public final class ActorRespawnRules {

    /** NPC {@code Respawn} flag bit ({@code loadnpc.hpp:67} @ f4bec41: {@code Respawn = 0x04}). */
    public static final int NPC_RESPAWN = 0x04;

    /** Creature {@code Respawn} flag bit ({@code loadcrea.hpp:38} @ f4bec41: {@code Respawn = 0x02}). */
    public static final int CREATURE_RESPAWN = 0x02;

    /** One actor's fate in a respawn pass. */
    public enum Decision {
        /** Leave the actor exactly as it is. */
        NONE,
        /** Reset to the record state (upstream {@code respawn}). */
        RESPAWN,
        /** Delete the corpse (upstream {@code clearCorpse}). */
        CLEAR_CORPSE
    }

    /** One leveled-list marker's fate in a respawn pass. */
    public enum LevListDecision {
        /** Leave the spawned actor exactly as it is. */
        NONE,
        /** Spawn a fresh creature (upstream {@code mSpawn = true}). */
        SPAWN
    }

    private ActorRespawnRules() {
    }

    /** True when NPC flags carry the {@code Respawn} bit. */
    public static boolean isNpcRespawnFlagged(int npcFlags) {
        return (npcFlags & NPC_RESPAWN) != 0;
    }

    /** True when {@code npc}'s record is respawn-flagged; null reads false. */
    public static boolean isNpcRespawnFlagged(EsmNpc npc) {
        return npc != null && isNpcRespawnFlagged(npc.flags);
    }

    /** True when creature flags carry the {@code Respawn} bit. */
    public static boolean isCreatureRespawnFlagged(int creatureFlags) {
        return (creatureFlags & CREATURE_RESPAWN) != 0;
    }

    /** True when {@code creature}'s record is respawn-flagged; null reads false. */
    public static boolean isCreatureRespawnFlagged(EsmCreature creature) {
        return creature != null && isCreatureRespawnFlagged(creature.flags);
    }

    /** True when NPC record-header flags carry {@code FLAG_Persistent} (0x400). */
    public static boolean isNpcPersistent(int recordFlags) {
        return (recordFlags & EsmNpc.FLAG_PERSISTENT) != 0;
    }

    /** True when {@code npc} is persistent; null reads false ({@code npc.cpp:431-435}). */
    public static boolean isNpcPersistent(EsmNpc npc) {
        return npc != null && isNpcPersistent(npc.recordFlags);
    }

    /** True when creature record-header flags carry {@code FLAG_Persistent} (0x400). */
    public static boolean isCreaturePersistent(int recordFlags) {
        return (recordFlags & EsmCreature.FLAG_PERSISTENT) != 0;
    }

    /** True when {@code creature} is persistent; null reads false ({@code creature.cpp:615-619}). */
    public static boolean isCreaturePersistent(EsmCreature creature) {
        return creature != null && isCreaturePersistent(creature.recordFlags);
    }

    /**
     * The respawn delay for one actor ({@code creature.cpp:848-849}
     * @ f4bec41): {@code fCorpseClearDelay} at {@code count == 0},
     * else {@code min(fCorpseRespawnDelay, fCorpseClearDelay)}.
     */
    public static float respawnDelay(int count, float fCorpseRespawnDelay, float fCorpseClearDelay) {
        return count == 0 ? fCorpseClearDelay
                : Math.min(fCorpseRespawnDelay, fCorpseClearDelay);
    }

    /**
     * Age in hours of a death stamp at {@code (nowHour, nowDay)}:
     * {@code (nowDay - deathDay) * 24 + (nowHour - deathHour)},
     * the same arithmetic as
     * {@link CellStateRemainderSection#respawnAgeHours}.
     */
    public static double ageHours(float deathHour, int deathDay, float nowHour, int nowDay) {
        double days = (double) nowDay - (double) deathDay;
        return days * 24.0 + ((double) nowHour - (double) deathHour);
    }

    /**
     * True when {@code deathStamp + delayHours <= now} in
     * {@code (hour, day)} stamps (upstream {@code creature.cpp:852}
     * @ f4bec41; inclusive, unlike the container gate). An
     * invalid hour on either stamp -- non-finite or outside
     * {@code [0, 24)}, the {@code TimeStamp} invariant -- reads
     * not due, so a poisoned stamp never respawns or clears.
     */
    public static boolean isDue(float deathHour, int deathDay,
                                float nowHour, int nowDay, float delayHours) {
        if (!isValidHour(deathHour) || !isValidHour(nowHour)) {
            return false;
        }
        return ageHours(deathHour, deathDay, nowHour, nowDay) >= (double) delayHours;
    }

    /**
     * One actor's fate in a pass. {@code respawnDue} (flagged,
     * content-file-backed, past
     * {@link #respawnDelay(int, float, float)}) wins over
     * {@code clearDue} (dead, non-persistent, past
     * {@code fCorpseClearDelay}); see the precedence note above.
     * Both early-outs are upstream's own: {@code count > 0 && !dead}
     * and an unfinished death animation decide {@code NONE}
     * before either clock is consulted -- so an alive
     * {@code count == 0} actor <em>can</em> still respawn (its
     * count is restored, {@code creature.cpp:856-858} @ f4bec41),
     * exactly as upstream.
     */
    public static Decision decide(boolean respawnFlagged, boolean persistent, boolean hasContentFile,
                                  int count, boolean dead, boolean deathAnimFinished,
                                  float deathHour, int deathDay,
                                  float nowHour, int nowDay,
                                  float fCorpseRespawnDelay, float fCorpseClearDelay) {
        if (count > 0 && !dead) {
            return Decision.NONE;
        }
        if (!deathAnimFinished) {
            return Decision.NONE;
        }
        if (respawnFlagged && hasContentFile
                && isDue(deathHour, deathDay, nowHour, nowDay,
                        respawnDelay(count, fCorpseRespawnDelay, fCorpseClearDelay))) {
            return Decision.RESPAWN;
        }
        if (dead && !persistent
                && isDue(deathHour, deathDay, nowHour, nowDay, fCorpseClearDelay)) {
            return Decision.CLEAR_CORPSE;
        }
        return Decision.NONE;
    }

    /**
     * True when a live creature actor was spawned by the leveled
     * list its ref names, not placed directly. Java's
     * {@code placeLevc} fuses the two: the actor's
     * {@code CellRef} carries the marker (list) id while its
     * record is the concrete creature the pick landed on, where
     * a direct CREA placement (and every other
     * {@code buildCreature} caller) carries the creature's own
     * id on both. Null/empty on either side reads false, so
     * record-less test actors stay on the actor branch.
     */
    public static boolean isLevListSpawned(EsmCreature crea, String refId) {
        return crea != null && crea.id != null && !crea.id.isEmpty()
            && refId != null && !refId.isEmpty()
            && !crea.id.equalsIgnoreCase(refId);
    }

    /**
     * One leveled-list marker's fate ({@code
     * creaturelevlist.cpp:72-100} @ f4bec41, run from
     * {@code cellstore.cpp:1249-1254} and, for moved lists,
     * {@code :1271-1272}): a marker already pending spawn
     * ({@code mSpawn}, {@code :77-78}) decides {@code NONE}; a
     * missing spawned creature ({@code :98-99}) or one at count
     * 0 ({@code :84-85}, alive or dead, no clock consulted)
     * decides {@code SPAWN}; a dead spawned creature past
     * {@code min(fCorpseRespawnDelay, fCorpseClearDelay)}
     * ({@code :86-95}) decides {@code SPAWN}. The concrete
     * creature's own Respawn flag and death animation never
     * gate this branch upstream. Java stores no {@code mSpawn}
     * yet, so the pass always feeds {@code spawnPending = false}.
     */
    public static LevListDecision decideLevList(boolean spawnPending, boolean spawnedExists,
                                                int spawnedCount, boolean spawnedDead,
                                                float deathHour, int deathDay,
                                                float nowHour, int nowDay,
                                                float fCorpseRespawnDelay, float fCorpseClearDelay) {
        if (spawnPending) {
            return LevListDecision.NONE;
        }
        if (!spawnedExists || spawnedCount == 0) {
            return LevListDecision.SPAWN;
        }
        if (spawnedDead && isDue(deathHour, deathDay, nowHour, nowDay,
                Math.min(fCorpseRespawnDelay, fCorpseClearDelay))) {
            return LevListDecision.SPAWN;
        }
        return LevListDecision.NONE;
    }

    /**
     * One moved-here actor's fate: upstream's target-store loop
     * ({@code cellstore.cpp:1255-1277} @ f4bec41) runs
     * {@code clearCorpse} only on moved-in Creature/NPC refs --
     * never {@code respawn}, which the origin store's loop
     * already ran on the current pointer. The test is
     * {@code clearCorpse}'s own ({@code cellstore.cpp:1146-1157}
     * @ f4bec41): dead, death animation finished, non-persistent,
     * past {@code fCorpseClearDelay}; deleted refs never reach
     * here (the loop skips them, {@code :1263-1264}).
     */
    public static Decision decideMovedHere(boolean persistent, boolean dead,
                                           boolean deathAnimFinished,
                                           float deathHour, int deathDay,
                                           float nowHour, int nowDay, float fCorpseClearDelay) {
        if (!deathAnimFinished) {
            return Decision.NONE;
        }
        if (dead && !persistent
                && isDue(deathHour, deathDay, nowHour, nowDay, fCorpseClearDelay)) {
            return Decision.CLEAR_CORPSE;
        }
        return Decision.NONE;
    }

    private static boolean isValidHour(float hour) {
        return Float.isFinite(hour) && hour >= 0.0f && hour < 24.0f;
    }
}
