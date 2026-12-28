package io.github.jvmmw.save;

import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmNpc;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice A (Batch BP finding): pure actor-respawn decisions
 * ({@link ActorRespawnRules}). Death 7.5h day 1234 at the vanilla
 * 72h delays is due from 7.5h day 1237 (inclusive
 * {@code <=}, upstream {@code creature.cpp:852} @ f4bec41) and
 * not due one hour earlier; the cell-level
 * {@code iMonthsToRespawn} gate never appears here (ungated,
 * {@code cellstore.cpp:1236-1254} @ f4bec41).
 */
class ActorRespawnRulesTest {

    private static ActorRespawnRules.Decision decide(boolean flagged, boolean persistent,
                                                     boolean content, int count, boolean dead,
                                                     boolean animFinished,
                                                     float deathHour, int deathDay,
                                                     float nowHour, int nowDay) {
        return ActorRespawnRules.decide(flagged, persistent, content, count, dead, animFinished,
            deathHour, deathDay, nowHour, nowDay, 72f, 72f);
    }

    @Test
    void respawnFlagBitsDifferPerKind() {
        // NPC Respawn = 0x04 (loadnpc.hpp:67); 0x02 there is Essential.
        assertEquals(0x04, ActorRespawnRules.NPC_RESPAWN);
        assertTrue(ActorRespawnRules.isNpcRespawnFlagged(0x04));
        assertTrue(ActorRespawnRules.isNpcRespawnFlagged(0x05));
        assertFalse(ActorRespawnRules.isNpcRespawnFlagged(0x02));
        assertFalse(ActorRespawnRules.isNpcRespawnFlagged(0x01));
        EsmNpc npc = new EsmNpc();
        npc.flags = 0x04;
        assertTrue(ActorRespawnRules.isNpcRespawnFlagged(npc));
        npc.flags = 0x02;
        assertFalse(ActorRespawnRules.isNpcRespawnFlagged(npc));
        assertFalse(ActorRespawnRules.isNpcRespawnFlagged((EsmNpc) null));

        // Creature Respawn = 0x02 (loadcrea.hpp:38); 0x04 there is Weapon.
        assertEquals(0x02, ActorRespawnRules.CREATURE_RESPAWN);
        assertTrue(ActorRespawnRules.isCreatureRespawnFlagged(0x02));
        assertTrue(ActorRespawnRules.isCreatureRespawnFlagged(0x03));
        assertFalse(ActorRespawnRules.isCreatureRespawnFlagged(0x04));
        assertFalse(ActorRespawnRules.isCreatureRespawnFlagged(0x01));
        EsmCreature crea = new EsmCreature();
        crea.flags = 0x02;
        assertTrue(ActorRespawnRules.isCreatureRespawnFlagged(crea));
        crea.flags = 0x04;
        assertFalse(ActorRespawnRules.isCreatureRespawnFlagged(crea));
        assertFalse(ActorRespawnRules.isCreatureRespawnFlagged((EsmCreature) null));
    }

    @Test
    void persistentReadsRecordHeaderFlagOnly() {
        // ESM::FLAG_Persistent = 0x400 (esmcommon.hpp:20 @ f4bec41);
        // npc.cpp:435 / creature.cpp:618 test mRecordFlags, never the
        // FLAG subrecord byte.
        assertEquals(0x400, EsmNpc.FLAG_PERSISTENT);
        assertTrue(ActorRespawnRules.isNpcPersistent(0x400));
        assertTrue(ActorRespawnRules.isNpcPersistent(0x401));
        assertFalse(ActorRespawnRules.isNpcPersistent(0x01));
        assertFalse(ActorRespawnRules.isNpcPersistent(0));
        EsmNpc npc = new EsmNpc();
        npc.flags = 0x1F;
        assertFalse(ActorRespawnRules.isNpcPersistent(npc));
        npc.recordFlags = EsmNpc.FLAG_PERSISTENT;
        assertTrue(ActorRespawnRules.isNpcPersistent(npc));
        assertTrue(npc.persistent());
        assertFalse(ActorRespawnRules.isNpcPersistent((EsmNpc) null));

        assertEquals(0x400, EsmCreature.FLAG_PERSISTENT);
        assertTrue(ActorRespawnRules.isCreaturePersistent(0x400));
        assertFalse(ActorRespawnRules.isCreaturePersistent(0xFF));
        EsmCreature crea = new EsmCreature();
        crea.flags = 0xFF;
        assertFalse(ActorRespawnRules.isCreaturePersistent(crea));
        crea.recordFlags = EsmCreature.FLAG_PERSISTENT;
        assertTrue(ActorRespawnRules.isCreaturePersistent(crea));
        assertTrue(crea.persistent());
        assertFalse(ActorRespawnRules.isCreaturePersistent((EsmCreature) null));
    }

    @Test
    void respawnDelayChoosesClearAtZeroCountElseMin() {
        // creature.cpp:848-849 @ f4bec41.
        assertEquals(72f, ActorRespawnRules.respawnDelay(0, 24f, 72f), 0f);
        assertEquals(24f, ActorRespawnRules.respawnDelay(1, 24f, 72f), 0f);
        assertEquals(72f, ActorRespawnRules.respawnDelay(3, 96f, 72f), 0f);
        assertEquals(72.5f, ActorRespawnRules.respawnDelay(1, 72.5f, 96f), 0f);
    }

    @Test
    void dueBoundaryIsInclusiveAndUndueOneHourEarly() {
        // Death 7.5h day 1234 + 72h <= now first holds at 7.5h day 1237.
        assertTrue(ActorRespawnRules.isDue(7.5f, 1234, 7.5f, 1237, 72f));
        assertFalse(ActorRespawnRules.isDue(7.5f, 1234, 6.5f, 1237, 72f));
        assertTrue(ActorRespawnRules.isDue(7.5f, 1234, 7.6f, 1237, 72f));
        // Hour borrow across days: 23.5h day 1234 + 1h <= 0.5h day 1235.
        assertTrue(ActorRespawnRules.isDue(23.5f, 1234, 0.5f, 1235, 1f));
        assertFalse(ActorRespawnRules.isDue(23.5f, 1234, 0.4f, 1235, 1f));
        // Zero delay is due at the death instant itself.
        assertTrue(ActorRespawnRules.isDue(7.5f, 1234, 7.5f, 1234, 0f));
        // A death stamp in the future is never due at a positive delay.
        assertFalse(ActorRespawnRules.isDue(7.5f, 1235, 7.5f, 1234, 72f));
    }

    @Test
    void invalidStampsAndHoursNeverDue() {
        for (float bad : new float[] {Float.NaN, Float.POSITIVE_INFINITY, -1f, 24f, 25f}) {
            assertFalse(ActorRespawnRules.isDue(bad, 1234, 7.5f, 1237, 72f), "deathHour=" + bad);
            assertFalse(ActorRespawnRules.isDue(7.5f, 1234, bad, 1237, 72f), "nowHour=" + bad);
        }
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(true, false, true, 1, true, true, Float.NaN, 1234, 7.5f, 2000));
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(false, false, true, 1, true, true, 7.5f, 1234, Float.NaN, 2000));
    }

    @Test
    void decideRespawnsFlaggedDeadWhenDue() {
        // Due exactly at the boundary, count > 0 (min delay) and count == 0 (clear delay).
        assertEquals(ActorRespawnRules.Decision.RESPAWN,
            decide(true, false, true, 1, true, true, 7.5f, 1234, 7.5f, 1237));
        assertEquals(ActorRespawnRules.Decision.RESPAWN,
            decide(true, false, true, 0, true, true, 7.5f, 1234, 7.5f, 1237));
        // Persistent actors still respawn (no persistent gate upstream).
        assertEquals(ActorRespawnRules.Decision.RESPAWN,
            decide(true, true, true, 1, true, true, 7.5f, 1234, 7.5f, 1300));
        // Alive at count 0 with a finished death animation: upstream
        // restores the count (creature.cpp:856-858 @ f4bec41).
        assertEquals(ActorRespawnRules.Decision.RESPAWN,
            decide(true, false, true, 0, false, true, 7.5f, 1234, 7.5f, 1237));
    }

    @Test
    void decideClearsUnflaggedOrContentlessDeadWhenClearDue() {
        assertEquals(ActorRespawnRules.Decision.CLEAR_CORPSE,
            decide(false, false, true, 1, true, true, 7.5f, 1234, 7.5f, 1237));
        // No content file: respawn never fires (creature.cpp:854 @
        // f4bec41), but clearCorpse has no such gate.
        assertEquals(ActorRespawnRules.Decision.CLEAR_CORPSE,
            decide(true, false, false, 1, true, true, 7.5f, 1234, 7.5f, 1237));
        // Persistent corpses are never cleared.
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(false, true, true, 1, true, true, 7.5f, 1234, 7.5f, 2000));
    }

    @Test
    void decideNoneWhenUndueAliveOrAnimating() {
        // One hour before due: nothing happens, flagged or not.
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(true, false, true, 1, true, true, 7.5f, 1234, 6.5f, 1237));
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(false, false, true, 1, true, true, 7.5f, 1234, 6.5f, 1237));
        // Alive with count > 0 early-outs regardless of stamps (creature.cpp:837).
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(true, false, true, 1, false, true, 7.5f, 1234, 7.5f, 2000));
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(false, false, true, 2, false, false, 7.5f, 1234, 7.5f, 2000));
        // Unfinished death animation blocks both branches.
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(true, false, true, 1, true, false, 7.5f, 1234, 7.5f, 2000));
        assertEquals(ActorRespawnRules.Decision.NONE,
            decide(false, false, true, 1, true, false, 7.5f, 1234, 7.5f, 2000));
    }

    @Test
    void decideRespawnDelayCanBeatClearDelay() {
        // fRespawn 24h < fClear 96h: a flagged actor respawns at 24h,
        // long before it could clear; an unflagged one waits for 96h.
        assertEquals(ActorRespawnRules.Decision.RESPAWN,
            ActorRespawnRules.decide(true, false, true, 1, true, true,
                7.5f, 1234, 7.5f, 1235, 24f, 96f));
        assertEquals(ActorRespawnRules.Decision.NONE,
            ActorRespawnRules.decide(false, false, true, 1, true, true,
                7.5f, 1234, 7.5f, 1235, 24f, 96f));
        assertEquals(ActorRespawnRules.Decision.CLEAR_CORPSE,
            ActorRespawnRules.decide(false, false, true, 1, true, true,
                7.5f, 1234, 7.5f, 1238, 24f, 96f));
        // At count == 0 the respawn delay IS the clear delay (72h rule):
        // 24h respawn delay does not apply.
        assertEquals(ActorRespawnRules.Decision.NONE,
            ActorRespawnRules.decide(true, false, true, 0, true, true,
                7.5f, 1234, 7.5f, 1235, 24f, 96f));
    }
}
