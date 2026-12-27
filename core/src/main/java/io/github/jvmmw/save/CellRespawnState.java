package io.github.jvmmw.save;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Batch BA W3: live per-cell last-respawn state scaffold over the
 * Batch AY rules in {@link CellStateRemainderSection}.
 *
 * <p>Upstream shape (@ f4bec41): each loaded cell carries an
 * {@code mLastRespawn} {@code TimeStamp} (hour + DaysPassed day),
 * assigned unconditionally on load
 * ({@code cellstore.cpp:1001: mLastRespawn = TimeStamp(state.mLastRespawn)}),
 * where an absent {@code RESP} sub defaults to 0/0
 * ({@code components/esm3/cellstate.cpp:17-20}) and {@code RESP} is
 * always written back ({@code cellstate.cpp:30}). In
 * {@code CellStore::respawn} the container pass is gated by the
 * strict test {@code now - mLastRespawn > 24 * 30 * iMonthsToRespawn}
 * ({@code cellstore.cpp:1225}) and stamps
 * {@code mLastRespawn = now} <em>before</em> respawning containers
 * ({@code cellstore.cpp:1227-1233}); the actor passes below it
 * ({@code cellstore.cpp:1236-1254}) are <em>not</em> gated by that
 * test. The AY rules already encode the threshold/borrow and the
 * fail-open absent-{@code RESP} reading (never due, where upstream
 * would age the 0/0 default); this holder adds only the live
 * per-cell stamp that AY deferred ("there is no live per-cell
 * last-respawn state yet", {@code CellStateRemainderSection}
 * {@code respawnDue} seam).
 *
 * <p>Semantics, all fail-open and clock-free (the caller passes
 * {@code nowHour}/{@code nowDay} -- the app's
 * {@code calendar.getGameHour()} / {@code calendar.getDaysPassed()}
 * -- and {@code monthsToRespawn}, the GMST
 * {@code iMonthsToRespawn} the app reads as
 * {@code (int) gmstFloatOr("iMonthsToRespawn", 4)}; vanilla default
 * 4, {@code defaultgmsts.cpp:1957 @ f4bec41}):
 *
 * <ul>
 * <li>{@link #seed} stores the saved stamp when the scalars carry
 * {@code hasRespawn}; a null, absent, or no-{@code RESP} seed
 * replaces any prior stamp with "unseeded" (mirroring upstream's
 * unconditional load assignment, minus the 0/0 default).</li>
 * <li>{@link #isDue} consults the live stamp when seeded and
 * delegates to {@link CellStateRemainderSection#respawnDue}
 * unchanged (720h/month, strict {@code >}); unseeded it falls
 * back to the caller's scalars/remainders, and absent everywhere
 * reads not due at every {@code monthsToRespawn}.</li>
 * <li>{@link #stampNow} records the post-pass instant (upstream
 * {@code cellstore.cpp:1227}); an invalid hour (non-finite or
 * outside {@code [0, 24)}, the {@code TimeStamp} invariant) is a
 * no-op instead of poisoning the stamp.</li>
 * </ul>
 *
 * <p>Integrator seam (no live container respawn pass exists yet;
 * {@code CellSceneBuilder} containers are open/activate only): at
 * cell load / snapshot apply, {@code seed(cellKey, remainders)}
 * next to the AW suppression seeding; before the container
 * respawn pass, {@code isDue(cellKey, remainders, hour, day,
 * months)}; after a due pass, {@code stampNow(cellKey, hour, day)}
 * (or stamp once, pre-pass, to mirror {@code cellstore.cpp:1227}
 * exactly). Gate containers only -- never the actor respawn,
 * which upstream runs unconditionally. With no seed and no
 * remainders every call reads not due, so an unwired holder is
 * byte-identical to today. Not thread-safe; the app loop owns it.
 */
public final class CellRespawnState {

    /** One live last-respawn stamp: in-game hour + DaysPassed day. */
    public record Stamp(float hour, int day) {
    }

    private final Map<String, Stamp> stamps = new HashMap<>();

    /**
     * Stores {@code scalars}' saved stamp under {@code cellKey}
     * when it carries a respawn; otherwise clears any prior stamp
     * for the cell (unseeded reads not due). The stamp is keyed by
     * the caller's {@code cellKey} -- as in AY's scalars overload,
     * {@code scalars.cellKey()} plays no part. A null key reads as
     * {@code ""}, the {@link CellStateRemainderSection#scalarsFor}
     * convention. Returns true exactly when a stamp was stored.
     */
    public boolean seed(String cellKey, CellStateRemainders.CellScalars scalars) {
        String key = normalize(cellKey);
        if (scalars == null || !scalars.hasRespawn()) {
            stamps.remove(key);
            return false;
        }
        stamps.put(key, new Stamp(scalars.respawnHour(), scalars.respawnDay()));
        return true;
    }

    /** {@link #seed(String, CellScalars)} via {@link CellStateRemainderSection#scalarsFor}. */
    public boolean seed(String cellKey, CellStateRemainders remainders) {
        return seed(cellKey,
                CellStateRemainderSection.scalarsFor(remainders, cellKey).orElse(null));
    }

    /** True when this cell carries a live stamp. */
    public boolean isSeeded(String cellKey) {
        return stamps.containsKey(normalize(cellKey));
    }

    /** The live stamp for one cell; empty when unseeded. */
    public Optional<Stamp> lastStamp(String cellKey) {
        return Optional.ofNullable(stamps.get(normalize(cellKey)));
    }

    /**
     * True when the cell's last respawn is due at
     * {@code (nowHour, nowDay)} under {@code monthsToRespawn}:
     * the live stamp when seeded, else not due. Delegates to
     * {@link CellStateRemainderSection#respawnDue} over a
     * stamp-only scalars view so the threshold and hour-borrow
     * arithmetic stay AY's, never a copy.
     */
    public boolean isDue(String cellKey, float nowHour, int nowDay, int monthsToRespawn) {
        Stamp stamp = stamps.get(normalize(cellKey));
        if (stamp == null) {
            return false;
        }
        return CellStateRemainderSection.respawnDue(
                stampScalars(stamp), nowHour, nowDay, monthsToRespawn);
    }

    /**
     * {@link #isDue(String, float, int, int)} with an AY fallback:
     * the live stamp wins when seeded; unseeded, the caller's
     * scalars decide (absent/no-{@code RESP}/null reads false).
     */
    public boolean isDue(String cellKey, CellStateRemainders.CellScalars scalars,
                         float nowHour, int nowDay, int monthsToRespawn) {
        if (isSeeded(cellKey)) {
            return isDue(cellKey, nowHour, nowDay, monthsToRespawn);
        }
        return CellStateRemainderSection.respawnDue(scalars, nowHour, nowDay, monthsToRespawn);
    }

    /**
     * {@link #isDue(String, CellScalars, float, int, int)} via
     * {@link CellStateRemainderSection#scalarsFor}: the live stamp
     * wins when seeded; unseeded, the remainders decide.
     */
    public boolean isDue(String cellKey, CellStateRemainders remainders,
                         float nowHour, int nowDay, int monthsToRespawn) {
        if (isSeeded(cellKey)) {
            return isDue(cellKey, nowHour, nowDay, monthsToRespawn);
        }
        return CellStateRemainderSection.respawnDue(
                remainders, cellKey, nowHour, nowDay, monthsToRespawn);
    }

    /**
     * Age in hours of the live stamp at {@code (nowHour, nowDay)}
     * via {@link CellStateRemainderSection#respawnAgeHours};
     * empty when unseeded.
     */
    public OptionalDouble ageHours(String cellKey, float nowHour, int nowDay) {
        Stamp stamp = stamps.get(normalize(cellKey));
        return stamp == null ? OptionalDouble.empty()
                : CellStateRemainderSection.respawnAgeHours(
                        stampScalars(stamp), nowHour, nowDay);
    }

    /**
     * Records {@code (nowHour, nowDay)} as the cell's last-respawn
     * stamp, creating the entry when unseeded (upstream's
     * unconditional {@code mLastRespawn = now} assignment,
     * {@code cellstore.cpp:1227 @ f4bec41}). A non-finite hour or
     * one outside {@code [0, 24)} stores nothing and returns
     * false; otherwise returns true.
     */
    public boolean stampNow(String cellKey, float nowHour, int nowDay) {
        if (!Float.isFinite(nowHour) || nowHour < 0.0f || nowHour >= 24.0f) {
            return false;
        }
        stamps.put(normalize(cellKey), new Stamp(nowHour, nowDay));
        return true;
    }

    // Stamp-only Scalars view for AY delegation: hasRespawn plus
    // the stamp fields; every other flag false, key unused.
    private static CellStateRemainders.CellScalars stampScalars(Stamp stamp) {
        return new CellStateRemainders.CellScalars("", false, 0f, false, 0,
                true, stamp.hour(), stamp.day(),
                false, 0f, 0f, 0f, 0f, false, 0f, false, 0f, 0f, java.util.List.of());
    }

    private static String normalize(String cellKey) {
        return cellKey == null ? "" : cellKey;
    }
}
