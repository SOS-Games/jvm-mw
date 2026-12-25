package io.github.jvmmw.render;

import java.util.Locale;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Bed-activation decision for one activator placement, as a pure
 * value-in/value-out helper beside {@link CellSceneBuilder}.
 *
 * <p>Upstream has no bed class or bed action: {@code Activator::activate}
 * is a werewolf refusal or NullAction
 * (apps/openmw/mwclass/activator.cpp:116-131 @ f4bec41), and sleeping in a
 * bed happens only when the bed's own script runs ShowRestMenu
 * (apps/openmw/mwscript/guiextensions.cpp:49-61 @ f4bec41), gated by
 * {@code MechanicsManager::sleepInBed}
 * (apps/openmw/mwmechanics/mechanicsmanagerimp.cpp:937-962 @ f4bec41).
 * The one bed identifier in upstream code is the activator script id
 * starting with "Bed" (case-insensitive), used for the owned-bed crime
 * scope (mechanicsmanagerimp.cpp:911-913; ciStartsWith at
 * components/esm/stringrefid.cpp:120-123 @ f4bec41).
 *
 * <p>This helper therefore runs only where the standard (non-scripted)
 * activation action runs: it gives script-less beds, and beds whose
 * script failed to run, the same sleep prompt the script would have
 * opened, and leaves every other activator untouched. Scripted beds
 * keep precedence because callers try the script first and reach the
 * standard action only when no script handled the activation.
 * Record-id and display-name tokens are a jvm-mw fallback heuristic
 * for script-less beds; upstream has no such rule.
 */
public final class BedActivation {

    /** Outcome of one bed-activation decision. */
    public enum Kind {
        /** Open the rest/sleep dialog on {@code bedId} (owned flag rides along). */
        SLEEP,
        /** Werewolf refusal (sWerewolfRefusal); no sleep. */
        REFUSE_WEREWOLF,
        /** Enemies nearby refusal (sNotifyMessage2); no sleep. */
        REFUSE_ENEMIES,
        /** Not a bed: caller keeps the old activator result (""). */
        FALL_THROUGH
    }

    /**
     * One decision: kind, the bed record id to sleep on ("" when not a
     * bed), whether the placement is owned by someone else, and the
     * owner/faction ids the app-side crime commit needs.
     */
    public record Decision(Kind kind, String bedId, boolean owned, String owner, String faction) {
    }

    /**
     * Player-side inputs the app supplies: werewolf and enemies-nearby
     * flags, the player's faction rank by faction id (null result = not
     * a member), and whether a global variable is currently set
     * (nonzero). Null functions read as unknown: not a faction member,
     * no global set.
     */
    public record PlayerContext(boolean werewolf, boolean enemiesNearby,
                                Function<String, Integer> factionRank,
                                Predicate<String> globalSet) {
        public static PlayerContext empty() {
            return new PlayerContext(false, false, null, null);
        }
    }

    private BedActivation() {
    }

    /**
     * Upstream bed identifier (mechanicsmanagerimp.cpp:911-913 @ f4bec41):
     * an activator whose script id case-insensitively starts with "bed".
     */
    public static boolean isBedScript(String scriptId) {
        return scriptId != null && scriptId.length() >= 3
            && scriptId.regionMatches(true, 0, "bed", 0, 3);
    }

    /**
     * True when this placement is a bed activator: record type ACTI and
     * either the upstream Bed-script rule or a "bed"/"bedroll" token in
     * the record id or display name (script-less fallback).
     */
    public static boolean isBed(String rec, String refId, String name, String scriptId) {
        if (rec == null || !"ACTI".equalsIgnoreCase(rec)) {
            return false;
        }
        if (isBedScript(scriptId)) {
            return true;
        }
        return hasBedToken(refId) || hasBedToken(name);
    }

    /**
     * Bed decision in upstream sleepInBed order
     * (mechanicsmanagerimp.cpp:939-962 @ f4bec41): not a bed falls
     * through; a werewolf is refused first; enemies nearby refuse next;
     * otherwise sleep, carrying the owned-bed flag from isOwned
     * (mechanicsmanagerimp.cpp:88-116 @ f4bec41) for the app-side crime
     * commit. A seen-witness block (sNotifyMessage64) needs live
     * witnesses and stays app-side.
     */
    public static Decision decide(String rec, String refId, String name, String scriptId,
                                  String owner, String faction, int factionRank,
                                  String globalVariable, PlayerContext player) {
        String id = refId == null ? "" : refId;
        if (!isBed(rec, id, name, scriptId)) {
            return new Decision(Kind.FALL_THROUGH, "", false, "", "");
        }
        PlayerContext ctx = player == null ? PlayerContext.empty() : player;
        String own = owner == null ? "" : owner;
        String fac = faction == null ? "" : faction;
        if (ctx.werewolf()) {
            return new Decision(Kind.REFUSE_WEREWOLF, id, false, own, fac);
        }
        if (ctx.enemiesNearby()) {
            return new Decision(Kind.REFUSE_ENEMIES, id, false, own, fac);
        }
        boolean owned = isOwned(own, fac, factionRank, globalVariable, ctx);
        return new Decision(Kind.SLEEP, id, owned, own, fac);
    }

    /**
     * isOwned (mechanicsmanagerimp.cpp:88-116 @ f4bec41): a non-player
     * owner owns the bed; a faction owns it when the player is not a
     * member or ranks below the placement rank; a set global variable
     * clears both.
     */
    static boolean isOwned(String owner, String faction, int factionRank,
                           String globalVariable, PlayerContext ctx) {
        boolean owned = owner != null && !owner.isEmpty() && !"player".equalsIgnoreCase(owner);
        boolean factionOwned = false;
        if (faction != null && !faction.isEmpty()) {
            Integer rank = ctx.factionRank() == null ? null : ctx.factionRank().apply(faction);
            factionOwned = rank == null || rank < factionRank;
        }
        if (globalVariable != null && !globalVariable.isEmpty()
                && ctx.globalSet() != null && ctx.globalSet().test(globalVariable)) {
            owned = false;
            factionOwned = false;
        }
        return owned || factionOwned;
    }

    /** A "bed"/"bedroll" word token, so "bedlam" and "embedded" stay out. */
    private static boolean hasBedToken(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.equals("bed") || token.equals("bedroll")) {
                return true;
            }
        }
        return false;
    }
}
