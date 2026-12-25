package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmObject;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * World-book E dispatch seam: a placed BOOK record must surface on the
 * single {@code scanE} pass as winner 4 with {@code EPick.book} set, so
 * the app E handler opens the reading pane instead of falling through
 * to the take path. Headless only: real {@code ItemTake.add} flagging
 * and the real {@code CellSceneBuilder.EPick} constructor over trivial
 * fixtures — no AABB scan, no GL. Upstream: Book::activate returns
 * ActionRead (mwclass/book.cpp:55-71 @ f4bec41).
 */
class BookPickTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        return ref;
    }

    private static EsmObject object(String rec, String id) {
        EsmObject obj = new EsmObject();
        obj.rec = rec;
        obj.id = id;
        return obj;
    }

    private static ItemTake.Placed placed(ItemTake take, String rec, String id, CellRef ref) {
        return take.add(new SceneNode(), ref, object(rec, id));
    }

    private static DoorSwing.Hit doorHit(float dist) {
        return new DoorSwing.Hit(new DoorSwing.Placed(new SceneNode(), ref("door_ref")), dist);
    }

    @Test
    void bookFlagComesFromBookRecord() {
        ItemTake take = new ItemTake();
        EsmObject book = object("BOOK", "book_test");
        ItemTake.Placed placed = take.add(new SceneNode(), ref("book_test"), book);
        // ItemTake.add stamps the flag from the record type and keeps
        // the resolved record on the unit (the pane reads its text).
        assertTrue(placed.book);
        assertEquals("BOOK", placed.rec);
        assertSame(book, placed.unit.obj);
    }

    @Test
    void nonBookFlagStaysClear() {
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "WEAP", "sword_test", ref("sword_test"));
        assertFalse(placed.book);
    }

    @Test
    void soleBookPickExposesPlacedForReading() {
        ItemTake take = new ItemTake();
        CellRef ref = ref("book_test");
        ItemTake.Placed placed = placed(take, "BOOK", "book_test", ref);
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            null, null, new ItemTake.Hit(placed, 50f), null, null, null, 192f);
        // Sole finite candidate at 50: door/cont branches need a finite
        // rival, item branch 50 <= +INF acti/corpse => winner 4, and
        // the derivation exposes the placed book for the reading pane.
        assertEquals(4, pick.winner);
        assertSame(placed, pick.book);
        assertSame(ref, pick.ref);
    }

    @Test
    void soleNonBookPickExposesNoBook() {
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "WEAP", "sword_test", ref("sword_test"));
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            null, null, new ItemTake.Hit(placed, 50f), null, null, null, 192f);
        // Winner 4 without the book flag: the E handler must fall
        // through to the take path, never the reading pane.
        assertEquals(4, pick.winner);
        assertNull(pick.book);
    }

    @Test
    void nearerDoorSuppressesBook() {
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "BOOK", "book_test", ref("book_test"));
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            doorHit(30f), null, new ItemTake.Hit(placed, 50f), null, null, null, 192f);
        // Door 30 <= item 50 => winner 2; the book stays unexposed.
        assertEquals(2, pick.winner);
        assertNull(pick.book);
    }

    @Test
    void doorTieSuppressesBook() {
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "BOOK", "book_test", ref("book_test"));
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            doorHit(50f), null, new ItemTake.Hit(placed, 50f), null, null, null, 192f);
        // Door 50 <= item 50 (ties go to the door) => winner 2.
        assertEquals(2, pick.winner);
        assertNull(pick.book);
    }

    @Test
    void bookActorTieKeepsBook() {
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "BOOK", "book_test", ref("book_test"));
        NpcMannequin.ActorPick actor = new NpcMannequin.ActorPick(50f, "t", null);
        CellSceneBuilder.EPick pick = new CellSceneBuilder.EPick(
            null, null, new ItemTake.Hit(placed, 50f), actor, null, null, 192f);
        // Actor branch needs strict < (50 < 50 fails), so the item
        // branch wins the tie: winner 4 with the book exposed.
        assertEquals(4, pick.winner);
        assertSame(placed, pick.book);
    }

    @Test
    void defaultActivateOnBookOnlyLogsAndKeepsPlacement() {
        // The CellSceneBuilder default dispatch (activateFromEPick case
        // 4, and activateRef's item arm) lands here: a book only logs
        // its line and stays placed. The app E intercept exists to
        // pre-empt exactly this path for the E key.
        ItemTake take = new ItemTake();
        ItemTake.Placed placed = placed(take, "BOOK", "book_test", ref("book_test"));
        String msg = take.activate(new ItemTake.Hit(placed, 0f), new CellLighting());
        assertEquals("book book_test", msg);
        assertTrue(take.items.contains(placed));
    }
}
