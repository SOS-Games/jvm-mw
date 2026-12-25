package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bed-activation slice: a bed activator on the standard-action path
 * resolves to a sleep decision, a non-bed activator falls through
 * unchanged (""), and a scripted bed keeps scripted precedence because
 * the fallback only runs where the standard action runs (the app E
 * handler and AppActivation both try the script first — see
 * CellSceneBuilder.bedDecisionFor). Upstream: no bed class;
 * Activator::activate is NullAction (activator.cpp:116-131 @ f4bec41),
 * bed sleep is the bed script's ShowRestMenu (guiextensions.cpp:49-61
 * @ f4bec41) gated by sleepInBed (mechanicsmanagerimp.cpp:937-962
 * @ f4bec41), and the only upstream bed identifier is the activator
 * script id ci-starting with "Bed" (mechanicsmanagerimp.cpp:911-913
 * @ f4bec41). Headless: pure helper rows, the EPick winner-5 seam, and
 * the kind-to-message map — no builder instance, no GL.
 */
class BedActivationTest {

    private static BedActivation.PlayerContext ctx(boolean werewolf, boolean enemiesNearby) {
        return new BedActivation.PlayerContext(werewolf, enemiesNearby, null, null);
    }

    private static BedActivation.Decision decide(String rec, String refId, String name, String scriptId) {
        return BedActivation.decide(rec, refId, name, scriptId, "", "", -2, "",
            BedActivation.PlayerContext.empty());
    }

    // ---- Detection: upstream Bed-script rule ----

    @Test
    void bedScriptPrefixIsBed() {
        // mechanicsmanagerimp.cpp:912 getScript(...).startsWith("Bed"),
        // StringRefId::startsWith is ciStartsWith (stringrefid.cpp:120-123).
        assertTrue(BedActivation.isBedScript("Bed"));
        assertTrue(BedActivation.isBedScript("bedroll_sleep"));
        assertTrue(BedActivation.isBedScript("BEDSCRIPT"));
        assertFalse(BedActivation.isBedScript(""));
        assertFalse(BedActivation.isBedScript(null));
        assertFalse(BedActivation.isBedScript("be"));
        assertFalse(BedActivation.isBedScript("sleepbed"));
    }

    @Test
    void scriptedBedDecidesSleep() {
        BedActivation.Decision d = decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed");
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertEquals("furn_de_r_bed_01", d.bedId());
        assertFalse(d.owned());
    }

    // ---- Detection: script-less fallback tokens ----

    @Test
    void scriptlessBedByRecordTokenSleeps() {
        BedActivation.Decision d = decide("ACTI", "furn_com_bed_02", "", "");
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertEquals("furn_com_bed_02", d.bedId());
    }

    @Test
    void scriptlessBedrollByRecordTokenSleeps() {
        BedActivation.Decision d = decide("ACTI", "bedroll_01", "Bedroll", "");
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertEquals("bedroll_01", d.bedId());
    }

    @Test
    void scriptlessBedByNameTokenSleeps() {
        BedActivation.Decision d = decide("ACTI", "furn_de_r_rest_01", "Noble Bed", "");
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertEquals("furn_de_r_rest_01", d.bedId());
    }

    @Test
    void nonBedActivatorFallsThrough() {
        BedActivation.Decision d = decide("ACTI", "furn_de_r_table_01", "Table", "");
        assertEquals(BedActivation.Kind.FALL_THROUGH, d.kind());
        assertEquals("", d.bedId());
    }

    @Test
    void bedTokenInsideLongerWordStaysOut() {
        // Token rule: "bedlam"/"embedded" are not the bed token.
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            decide("ACTI", "bedlam_statue", "Bedlam Statue", "").kind());
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            decide("ACTI", "embedded_rug", "Rug", "").kind());
    }

    @Test
    void bedRecordOnNonActivatorTypeFallsThrough() {
        // Only ACTI placements reach the activator arm; a bed-id STAT
        // must never resolve to sleep.
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            decide("STAT", "furn_de_r_bed_01", "Bed", "Bed").kind());
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            decide(null, "furn_de_r_bed_01", "Bed", "Bed").kind());
    }

    // ---- Refusals, in sleepInBed order ----

    @Test
    void werewolfBedRefuses() {
        // mechanicsmanagerimp.cpp:939-943 / activator.cpp:118-129.
        BedActivation.Decision d = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "", -2, "", ctx(true, false));
        assertEquals(BedActivation.Kind.REFUSE_WEREWOLF, d.kind());
        assertEquals("furn_de_r_bed_01", d.bedId());
    }

    @Test
    void werewolfNonBedFallsThroughUnchanged() {
        // Slice scope: non-bed activators keep the old "" result here;
        // the all-activator werewolf refusal is deferred (see report).
        BedActivation.Decision d = BedActivation.decide("ACTI", "furn_de_r_table_01", "Table", "",
            "", "", -2, "", ctx(true, false));
        assertEquals(BedActivation.Kind.FALL_THROUGH, d.kind());
    }

    @Test
    void enemiesNearbyBedRefusesAfterWerewolfCheck() {
        // mechanicsmanagerimp.cpp:945-949; werewolf precedes enemies.
        BedActivation.Decision enemies = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "", -2, "", ctx(false, true));
        assertEquals(BedActivation.Kind.REFUSE_ENEMIES, enemies.kind());
        BedActivation.Decision both = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "", -2, "", ctx(true, true));
        assertEquals(BedActivation.Kind.REFUSE_WEREWOLF, both.kind());
    }

    // ---- Ownership: isOwned mirror (mechanicsmanagerimp.cpp:88-116) ----

    @Test
    void ownedByOtherNpcBedSleepsOwned() {
        BedActivation.Decision d = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "some_npc", "", -2, "", BedActivation.PlayerContext.empty());
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertTrue(d.owned());
        assertEquals("some_npc", d.owner());
    }

    @Test
    void playerOwnedBedIsNotOwned() {
        BedActivation.Decision d = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "Player", "", -2, "", BedActivation.PlayerContext.empty());
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertFalse(d.owned());
    }

    @Test
    void factionOwnedBedGatesOnRank() {
        // Not a member -> faction-owned; member below rank -> owned;
        // member at rank -> free. Contract rank fn: null = not member.
        BedActivation.PlayerContext stranger =
            new BedActivation.PlayerContext(false, false, f -> null, null);
        BedActivation.PlayerContext junior =
            new BedActivation.PlayerContext(false, false, f -> 1, null);
        BedActivation.PlayerContext senior =
            new BedActivation.PlayerContext(false, false, f -> 3, null);
        assertTrue(BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "telvanni", 2, "", stranger).owned());
        assertTrue(BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "telvanni", 2, "", junior).owned());
        assertFalse(BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "", "telvanni", 2, "", senior).owned());
    }

    @Test
    void setGlobalClearsOwnership() {
        // mechanicsmanagerimp.cpp:105-110: a set global clears both arms.
        BedActivation.PlayerContext ctx =
            new BedActivation.PlayerContext(false, false, f -> null, g -> true);
        BedActivation.Decision d = BedActivation.decide("ACTI", "furn_de_r_bed_01", "Bed", "Bed",
            "some_npc", "telvanni", 2, "some_global", ctx);
        assertEquals(BedActivation.Kind.SLEEP, d.kind());
        assertFalse(d.owned());
    }

    // ---- Builder seams ----

    @Test
    void soleBedActivatorPickExposesRefForArm() {
        // BookPickTest pattern over ActiPlaced: a sole finite activator
        // candidate wins slot 5 and EPick.ref is its CellRef, which is
        // what activateFromEPick case 5 / activateRef(key) dispatch on.
        CellRef ref = new CellRef();
        ref.refId = "furn_de_r_bed_01";
        CellSceneBuilder.ActiPlaced acti = new CellSceneBuilder.ActiPlaced(new SceneNode(), ref);
        acti.dist = 50f;
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            null, null, null, null, null, acti, 192f);
        assertEquals(5, pick.winner);
        assertSame(ref, pick.ref);
        assertSame(acti, pick.acti);
    }

    @Test
    void bedResultMessages() {
        // SLEEP/FALL_THROUGH keep the NullAction "" (activator.cpp:130);
        // refusals carry the upstream message keys.
        assertEquals("", CellSceneBuilder.bedResultMessage(BedActivation.Kind.SLEEP));
        assertEquals("", CellSceneBuilder.bedResultMessage(BedActivation.Kind.FALL_THROUGH));
        assertEquals("#{sWerewolfRefusal}",
            CellSceneBuilder.bedResultMessage(BedActivation.Kind.REFUSE_WEREWOLF));
        assertEquals("#{sNotifyMessage2}",
            CellSceneBuilder.bedResultMessage(BedActivation.Kind.REFUSE_ENEMIES));
    }

    @Test
    void nullInputsFallThroughSafely() {
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            BedActivation.decide(null, null, null, null, null, null, -2, null, null).kind());
        assertEquals(BedActivation.Kind.FALL_THROUGH,
            BedActivation.decide("ACTI", null, null, null, null, null, -2, null, null).kind());
    }
}
