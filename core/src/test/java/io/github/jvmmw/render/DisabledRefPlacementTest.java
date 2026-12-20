package io.github.jvmmw.render;

import io.github.jvmmw.esm.CellRef;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Slice 1 (Area A) of batch-next14: load-time disabled-ref scene gate.
 *
 * <p>Upstream anchors @ f4bec41: apps/openmw/mwworld/cellstore.cpp:286-290
 * (restored ref that is not enabled is re-enabled in the flag store, then
 * World::disable removes it from the scene; the store keeps the ref);
 * apps/openmw/mwworld/refdata.cpp:75-85 (RefData ctor defaults mEnabled(true)
 * at :81, mirrored by CellRef.enabled = true at esm/CellRef.java:18);
 * apps/openmw/mwworld/worldimp.cpp:718-738 (World::enable) and :758-785
 * (World::disable, incl. removeObjectFromScene at :779-784) -- the
 * live-toggle halves, deferred in this slice.
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it exists):
 * CellSceneBuilder gains the pure statics shouldPlace(CellRef) and
 * isDisabledOnlySkip(CellRef) beside farStatKept (render/CellSceneBuilder.java:2037-2039;
 * package-private static precedent LandMeshCoarseTest.java:179-186), a
 * skippedDisabled counter reset in begin() and appended in finishLog(), a
 * disabled gate in place() after the deleted/empty/marker guards
 * (:2431/:2435/:2440, before the actor dispatch at :2445), and the same gate
 * in placeFarStat() after its silent guard (:2047-2049). This test therefore
 * does not compile until the parent adds those statics.
 *
 * <p>Predicate definitions pinned here (contract Slice 1): shouldPlace =
 * non-null, not deleted, non-empty refId, not hidden marker, and enabled;
 * isDisabledOnlySkip = non-null, disabled, not deleted, non-empty refId, and
 * not hidden marker. Hidden markers are exactly EsmFile.isHiddenMarker
 * (esm/EsmFile.java:95-99): prisonmarker, divinemarker, templemarker,
 * northmarker, compared case-insensitively via toLowerCase.
 *
 * <p>Limitation: counter bucketing inside place()/placeFarStat() (disabled+
 * deleted counts as skippedDeleted, disabled+empty/marker as skippedUnknown,
 * disabled-alone as skippedDisabled) and the JvmMwApp snapshot seeding /
 * retain-on-live-toggle wiring are GL-adjacent app/scene code and are not
 * headless-testable here; they are verified GL-manual via the F3 finishLog
 * "disabled=" count. This suite covers only the two pure statics over real
 * CellRef fixtures (new CellRef(), enabled default true), with no GL or
 * scene nodes. A bare new CellRef() has refId "" (esm/CellRef.java:14), so
 * "fresh" below means a fresh enabled ref given a non-empty refId.
 */
class DisabledRefPlacementTest {

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        return ref;
    }

    private static CellRef disabledRef(String refId) {
        CellRef ref = ref(refId);
        ref.enabled = false;
        return ref;
    }

    // ---- shouldPlace ----

    @Test
    void shouldPlaceNullIsFalse() {
        assertFalse(CellSceneBuilder.shouldPlace(null));
    }

    @Test
    void shouldPlaceFreshEnabledIsTrue() {
        // CellRef.java:18: enabled defaults true on a fresh ref.
        CellRef fresh = ref("furn_de_r_table_01");
        assertTrue(fresh.enabled);
        assertTrue(CellSceneBuilder.shouldPlace(fresh));
    }

    @Test
    void shouldPlaceBareFreshRefIsFalseOnEmptyId() {
        // CellRef.java:14: refId defaults "", so a bare new CellRef() fails
        // the non-empty rule even though enabled defaults true.
        CellRef bare = new CellRef();
        assertTrue(bare.enabled);
        assertFalse(CellSceneBuilder.shouldPlace(bare));
    }

    @Test
    void shouldPlaceDisabledIsFalse() {
        assertFalse(CellSceneBuilder.shouldPlace(disabledRef("furn_de_r_table_01")));
    }

    @Test
    void shouldPlaceDeletedIsFalse() {
        CellRef deleted = ref("furn_de_r_table_01");
        deleted.deleted = true;
        assertFalse(CellSceneBuilder.shouldPlace(deleted));
    }

    @Test
    void shouldPlaceEmptyRefIdIsFalse() {
        assertFalse(CellSceneBuilder.shouldPlace(ref("")));
    }

    @Test
    void shouldPlaceHiddenMarkersAreFalse() {
        // EsmFile.java:95-99: the four invisible markers.
        for (String marker : new String[] {
                "prisonmarker", "divinemarker", "templemarker", "northmarker"}) {
            CellRef ref = ref(marker);
            assertTrue(ref.enabled, marker);
            assertFalse(CellSceneBuilder.shouldPlace(ref), marker);
        }
        // isHiddenMarker lowercases first (EsmFile.java:96).
        assertFalse(CellSceneBuilder.shouldPlace(ref("PrisonMarker")));
    }

    @Test
    void shouldPlaceEnabledMarkerIsFalse() {
        CellRef marker = ref("divinemarker");
        marker.enabled = true;
        assertFalse(CellSceneBuilder.shouldPlace(marker));
    }

    // ---- isDisabledOnlySkip ----

    @Test
    void isDisabledOnlySkipNullIsFalse() {
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(null));
    }

    @Test
    void isDisabledOnlySkipDisabledAloneIsTrue() {
        assertTrue(CellSceneBuilder.isDisabledOnlySkip(disabledRef("furn_de_r_table_01")));
    }

    @Test
    void isDisabledOnlySkipDisabledDeletedIsFalse() {
        CellRef ref = disabledRef("furn_de_r_table_01");
        ref.deleted = true;
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(ref));
    }

    @Test
    void isDisabledOnlySkipDisabledMarkerIsFalse() {
        for (String marker : new String[] {
                "prisonmarker", "divinemarker", "templemarker", "northmarker"}) {
            assertFalse(CellSceneBuilder.isDisabledOnlySkip(disabledRef(marker)), marker);
        }
    }

    @Test
    void isDisabledOnlySkipDisabledEmptyIsFalse() {
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(disabledRef("")));
    }

    @Test
    void isDisabledOnlySkipEnabledIsFalse() {
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(ref("furn_de_r_table_01")));
    }

    // ---- partition behind the place() counter bucketing ----

    @Test
    void predicatesPartitionRefsAsPlaceBuckets() {
        // enabled plain: placed (true, false).
        CellRef enabled = ref("furn_de_r_table_01");
        assertTrue(CellSceneBuilder.shouldPlace(enabled));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(enabled));

        // disabled alone: skippedDisabled (false, true).
        CellRef disabled = disabledRef("furn_de_r_table_01");
        assertFalse(CellSceneBuilder.shouldPlace(disabled));
        assertTrue(CellSceneBuilder.isDisabledOnlySkip(disabled));

        // Any additional legacy guard wins over the disabled bucket:
        // deleted -> skippedDeleted, empty/marker -> skippedUnknown (false, false).
        CellRef disabledDeleted = disabledRef("furn_de_r_table_01");
        disabledDeleted.deleted = true;
        assertFalse(CellSceneBuilder.shouldPlace(disabledDeleted));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(disabledDeleted));

        CellRef disabledEmpty = disabledRef("");
        assertFalse(CellSceneBuilder.shouldPlace(disabledEmpty));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(disabledEmpty));

        CellRef disabledMarker = disabledRef("northmarker");
        assertFalse(CellSceneBuilder.shouldPlace(disabledMarker));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(disabledMarker));

        CellRef enabledDeleted = ref("furn_de_r_table_01");
        enabledDeleted.deleted = true;
        assertFalse(CellSceneBuilder.shouldPlace(enabledDeleted));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(enabledDeleted));

        CellRef enabledMarker = ref("templemarker");
        assertFalse(CellSceneBuilder.shouldPlace(enabledMarker));
        assertFalse(CellSceneBuilder.isDisabledOnlySkip(enabledMarker));
    }
}
