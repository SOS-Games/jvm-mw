package io.github.jvmmw.save;

import io.github.jvmmw.esm.EsmObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Batch BD W1: pure container-respawn decision rules over the
 * Batch BA live stamp ({@link CellRespawnState}) and the AY
 * threshold ({@link CellStateRemainderSection#respawnDue}).
 *
 * <p>Upstream shape (@ f4bec41), verified in
 * {@code CellStore::respawn}
 * ({@code apps/openmw/mwworld/cellstore.cpp:1219-1234}): on a
 * loaded cell, when
 * {@code now - mLastRespawn > 24 * 30 * iMonthsToRespawn}
 * (:1225, consumed here only through BA's {@code isDue}), the
 * cell stamps {@code mLastRespawn = now} <em>first</em> (:1227)
 * and then calls {@code respawn} on every container (:1228-1233).
 * The actor passes below (:1236-1254) are <em>not</em> gated by
 * that test and are never consulted here. Per container,
 * {@code Container::respawn}
 * ({@code apps/openmw/mwclass/container.cpp:95-107} @ f4bec41)
 * does exactly two things, only when the record carries the
 * {@code Respawn} flag ({@code components/esm3/loadcont.hpp:47}
 * @ f4bec41, value 2): when the container was touched (custom
 * data present) it removes container scripts and clears the
 * custom data (:104-105); an untouched flagged container needs
 * nothing (:100-102), and an unflagged container is never
 * touched. Clearing the custom data discards the live
 * {@code ContainerStore}; the template contents refill lazily
 * on next access. There is no per-item restore upstream.
 *
 * <p>Java shape: {@code ContainerOpen.Placed} holds the template
 * ({@code List<EsmObject.ContItem>}, copied from the record at
 * placement) and fills its store from it once via
 * {@code ensureFilled}; nothing un-fills it yet. The equivalent
 * pure plan is therefore {@link #resetPlan}: the template list
 * verbatim, as fresh copies, for the integrator to refill from
 * (discarding the live store first). Applying the plan to an
 * untouched container is the identity upstream too -- its
 * contents already are the template.
 *
 * <p>Fail-open throughout: a null/absent/unseeded state reads
 * not due at every clock and month count (BA/AY semantics,
 * delegated unchanged), a null template plans no items, and an
 * unflagged container plans no reset. With no seed and no
 * remainders every call here is a no-op, byte-identical to the
 * pre-respawn behaviour. No live pass is wired by this slice.
 *
 * <p>Integrator seam (pass site, exactly as BA deferred it):
 * at cell load, after the cell's containers are placed
 * ({@code CellSceneBuilder} has registered them with
 * {@code ContainerOpen}), seed via
 * {@code CellRespawnState.seed(cellKey, remainders)} next to the
 * AW suppression seeding. Before the container reset pass,
 * consult {@link #shouldRespawn(CellRespawnState, String, float,
 * int, int)}; for each placed container whose record
 * {@link #isRespawnFlagged(EsmObject) is respawn-flagged}, refill
 * its store from {@link #resetPlan(List)} over its template
 * (discarding the live store, the Java analogue of clearing
 * custom data; container-script removal upstream has no Java
 * surface yet). Once the pass runs -- upstream stamps once,
 * before the loop, at {@code cellstore.cpp:1227} -- record it via
 * {@link #applyAfterReset} (or pre-stamp at the pass head to
 * mirror :1227 exactly; the value is the same).
 */
public final class ContainerRespawnRules {

    /**
     * CONT {@code Respawn} flag bit ({@code loadcont.hpp:47}
     * @ f4bec41: {@code Respawn = 2}). {@link EsmObject} carries
     * only {@code CONT_ORGANIC} (0x1) today, so the bit lives
     * here beside its sole consumer.
     */
    public static final int CONT_RESPAWN = 0x2;

    private ContainerRespawnRules() {
    }

    /**
     * True when the cell's last container respawn is due at
     * {@code (nowHour, nowDay)} under {@code monthsToRespawn}:
     * BA's {@code isDue} unchanged (720h/month, strict
     * {@code >}). A null or unseeded state reads false at every
     * clock -- the fail-open absent-{@code RESP} reading.
     */
    public static boolean shouldRespawn(CellRespawnState state, String cellKey,
                                        float nowHour, int nowDay, int monthsToRespawn) {
        return state != null && state.isDue(cellKey, nowHour, nowDay, monthsToRespawn);
    }

    /**
     * {@link #shouldRespawn(CellRespawnState, String, float, int,
     * int)} with BA's AY fallback: the live stamp wins when
     * seeded; unseeded, the caller's scalars decide
     * (absent/no-{@code RESP}/null reads false).
     */
    public static boolean shouldRespawn(CellRespawnState state, String cellKey,
                                        CellStateRemainders.CellScalars scalars,
                                        float nowHour, int nowDay, int monthsToRespawn) {
        return state != null
                && state.isDue(cellKey, scalars, nowHour, nowDay, monthsToRespawn);
    }

    /**
     * {@link #shouldRespawn(CellRespawnState, String,
     * CellScalars, float, int, int)} via
     * {@link CellStateRemainderSection#scalarsFor}.
     */
    public static boolean shouldRespawn(CellRespawnState state, String cellKey,
                                        CellStateRemainders remainders,
                                        float nowHour, int nowDay, int monthsToRespawn) {
        return state != null
                && state.isDue(cellKey, remainders, nowHour, nowDay, monthsToRespawn);
    }

    /** True when CONT flags carry the {@code Respawn} bit. */
    public static boolean isRespawnFlagged(int containerFlags) {
        return (containerFlags & CONT_RESPAWN) != 0;
    }

    /**
     * True when {@code container}'s record is respawn-flagged;
     * null reads false. Upstream's per-container gate
     * ({@code container.cpp:98} @ f4bec41): unflagged containers
     * keep their live contents forever.
     */
    public static boolean isRespawnFlagged(EsmObject container) {
        return container != null && isRespawnFlagged(container.containerFlags);
    }

    /**
     * The items a due pass restores into one container: its
     * template verbatim -- same ids, counts, and order -- as
     * fresh {@link EsmObject.ContItem} copies, so mutating the
     * plan or the source afterwards cannot alias. Null entries
     * and a null template plan nothing (empty list): upstream's
     * cleared container refills from its record, and a container
     * with no template contents refills empty. No flag test
     * here; gate with {@link #resetPlanFor(int, List)} or
     * {@link #isRespawnFlagged(EsmObject)} at the pass site.
     * Returns an immutable list.
     */
    public static List<EsmObject.ContItem> resetPlan(List<EsmObject.ContItem> containerTemplate) {
        if (containerTemplate == null || containerTemplate.isEmpty()) {
            return List.of();
        }
        List<EsmObject.ContItem> plan = new ArrayList<>(containerTemplate.size());
        for (EsmObject.ContItem item : containerTemplate) {
            if (item != null) {
                plan.add(new EsmObject.ContItem(item.item, item.count));
            }
        }
        return List.copyOf(plan);
    }

    /**
     * {@link #resetPlan(List)} gated by the upstream per-container
     * flag test: an unflagged container's plan is empty (never
     * reset, {@code container.cpp:98} @ f4bec41); a flagged
     * container's plan is its template verbatim.
     */
    public static List<EsmObject.ContItem> resetPlanFor(int containerFlags,
                                                        List<EsmObject.ContItem> containerTemplate) {
        return isRespawnFlagged(containerFlags) ? resetPlan(containerTemplate) : List.of();
    }

    /** {@link #resetPlanFor(int, List)} over a record; null reads unflagged. */
    public static List<EsmObject.ContItem> resetPlanFor(EsmObject container,
                                                        List<EsmObject.ContItem> containerTemplate) {
        return isRespawnFlagged(container)
                ? resetPlan(containerTemplate) : List.of();
    }

    /**
     * The stamp a completed pass records: {@code (nowHour,
     * nowDay)} as a {@link CellRespawnState.Stamp}, empty when
     * the hour is non-finite or outside {@code [0, 24)} -- the
     * {@code TimeStamp} invariant BA's {@code stampNow} enforces,
     * so an invalid clock stamps nothing instead of poisoning
     * the cell. Upstream stamps unconditionally once due
     * ({@code cellstore.cpp:1227} @ f4bec41).
     */
    public static Optional<CellRespawnState.Stamp> afterResetStampValue(float nowHour, int nowDay) {
        if (!Float.isFinite(nowHour) || nowHour < 0.0f || nowHour >= 24.0f) {
            return Optional.empty();
        }
        return Optional.of(new CellRespawnState.Stamp(nowHour, nowDay));
    }

    /**
     * Records the post-pass instant on {@code state} via
     * {@link CellRespawnState#stampNow} (creating the entry when
     * unseeded, as upstream's unconditional assignment does).
     * Returns false -- storing nothing -- for a null state or an
     * invalid hour; true exactly when the stamp was stored.
     */
    public static boolean applyAfterReset(CellRespawnState state, String cellKey,
                                          float nowHour, int nowDay) {
        return state != null && state.stampNow(cellKey, nowHour, nowDay);
    }
}
