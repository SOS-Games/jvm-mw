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
 * when its clear delay passes. The leveled-list branch
 * ({@code cellstore.cpp:1249-1254},
 * {@code creaturelevlist.cpp:72-100} @ f4bec41, keyed on the
 * spawned actor and {@code mSpawn}) and the moved-here branch
 * ({@code cellstore.cpp:1255-1277}) have no Java live state yet
 * and are out of scope here.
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
 * pass for that actor. Gate nothing on {@link CellRespawnState}:
 * the cell stamp gates containers only.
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

    private static boolean isValidHour(float hour) {
        return Float.isFinite(hour) && hour >= 0.0f && hour < 24.0f;
    }
}
