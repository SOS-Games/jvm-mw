package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmBodyPart;
import io.github.jvmmw.esm.EsmRace;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure race/sex selection for the third-person player body.
 *
 * <p>Upstream writes the chosen race, sex, head, and hair onto the
 * Player NPC record and re-renders the avatar from that record
 * (mechanicsmanagerimp.cpp:426-447 @ f4bec41, setPlayerRace). The
 * body skins then resolve per race and sex in NpcAnimation:
 * playable skin parts of the record's race, same-gender parts win,
 * male parts stand in for females only when female parts are
 * missing, and males never take female parts
 * (npcanimation.cpp:1161-1291 @ f4bec41, getBodyParts; the Java
 * port of the same selection is NpcMannequin.racialSkin). Head and
 * hair are not part of that skin map (npcanimation.cpp:1181-1191
 * @ f4bec41 starts at the neck); they ride the record's head/hair
 * ids, whose chargen lists filter by playable skin, exact gender,
 * non-first-person, and race (race.cpp:324-344 @ f4bec41).
 *
 * <p>Absent data — no identity, or no race chosen yet — selects
 * nothing ({@code useIdentity} false, {@code select} null, empty
 * clone key). Callers then keep today's heuristic template pick
 * bit-for-bit instead of dressing a body from invented defaults.
 */
public final class PlayerBodyRules {

    /** Default skeleton family for a race and sex (see {@link #skeletonKind}). */
    public enum SkeletonKind {
        BEAST,
        FEMALE,
        MALE
    }

    /**
     * The selected third-person body identity: race normalized to
     * lowercase (record maps key lowercase while dialogs hand out
     * file-case ids), sex as chosen, and the chosen head/hair
     * body-part ids, empty while unchosen.
     */
    public record Selection(String raceId, boolean female, String headId, String hairId) {
    }

    private PlayerBodyRules() {
    }

    /**
     * True when the identity carries a chosen race the builder can
     * dress from. Sex/head/hair may still be defaults; only the
     * race gates the identity path, because the fallback template
     * supplies any unchosen head/hair and the skeleton/skins all
     * key off race plus sex.
     */
    public static boolean useIdentity(PlayerIdentity identity) {
        return identity != null && identity.raceId != null && !identity.raceId.isEmpty();
    }

    /** The selection for an identity, or null when {@link #useIdentity} is false. */
    public static Selection select(PlayerIdentity identity) {
        if (!useIdentity(identity)) {
            return null;
        }
        return new Selection(
            identity.raceId.toLowerCase(Locale.ROOT),
            identity.female,
            identity.headId != null ? identity.headId : "",
            identity.hairId != null ? identity.hairId : "");
    }

    /**
     * Cache/clone key for a selection (upstream caches body parts
     * per race-and-flags pair, npcanimation.cpp:1158-1173
     * @ f4bec41): lowercase race, sex, head, and hair joined so two
     * feeds of the same chosen body key alike regardless of id
     * casing. The empty string means no identity — callers keep
     * today's heuristic clone path.
     */
    public static String cloneKey(Selection selection) {
        if (selection == null) {
            return "";
        }
        String race = selection.raceId() != null ? selection.raceId() : "";
        String head = selection.headId() != null ? selection.headId() : "";
        String hair = selection.hairId() != null ? selection.hairId() : "";
        return race.toLowerCase(Locale.ROOT) + "|" + (selection.female() ? "female" : "male") + "|"
            + head.toLowerCase(Locale.ROOT) + "|"
            + hair.toLowerCase(Locale.ROOT);
    }

    /** {@link #cloneKey(Selection)} for an identity; empty without a chosen race. */
    public static String cloneKey(PlayerIdentity identity) {
        return cloneKey(select(identity));
    }

    /**
     * Chosen head/hair id over the fallback template's, the same
     * precedence the synthetic player template applies
     * (mechanicsmanagerimp.cpp:436-437 @ f4bec41 writes the chosen
     * ids onto the record). An empty choice keeps the fallback.
     */
    public static String chosenPartId(String chosenId, String fallbackId) {
        if (chosenId != null && !chosenId.isEmpty()) {
            return chosenId;
        }
        return fallbackId != null ? fallbackId : "";
    }

    /**
     * Third-person racial skins for one race and sex, keyed by mesh
     * part ({@code EsmBodyPart.MP_NECK}..{@code MP_TAIL}): playable
     * skin parts of the race, same-gender preferred, male parts as
     * the female fallback, never the reverse
     * (npcanimation.cpp:1200-1288 @ f4bec41). First-person parts,
     * vampire parts, head, and hair are excluded — head/hair
     * resolve from the identity ids ({@link Selection#headId()}),
     * and vampire heads swap in separately
     * (npcanimation.cpp:63-78 @ f4bec41). Race compares
     * case-insensitively. Null or empty input selects nothing.
     */
    public static Map<Integer, EsmBodyPart> racialSkins(Collection<EsmBodyPart> bodies,
                                                        String raceId, boolean female) {
        Map<Integer, EsmBodyPart> skins = new LinkedHashMap<>();
        if (bodies == null || raceId == null || raceId.isEmpty()) {
            return skins;
        }
        String race = raceId.toLowerCase(Locale.ROOT);
        for (EsmBodyPart body : bodies) {
            if (body == null || body.notPlayable() || body.type != EsmBodyPart.MT_SKIN
                    || body.vampire != 0) {
                continue;
            }
            if (body.race == null || !body.race.toLowerCase(Locale.ROOT).equals(race)) {
                continue;
            }
            if (body.firstPerson()) {
                continue;
            }
            if (body.part == EsmBodyPart.MP_HEAD || body.part == EsmBodyPart.MP_HAIR) {
                continue;
            }
            boolean sameGender = body.female() == female;
            if (!sameGender && !(female && !body.female())) {
                continue;
            }
            EsmBodyPart held = skins.get(body.part);
            if (held == null || (sameGender && held.female() != female)) {
                skins.put(body.part, body);
            }
        }
        return skins;
    }

    /**
     * Skeleton family for a race and sex: beast races take the
     * beast skeleton regardless of sex, other races split by sex
     * (actorutil.cpp:10-19 @ f4bec41, getActorSkeleton third-person
     * arm; the Java default skeleton pick in NpcMannequin mirrors
     * it). A missing race record splits by sex alone.
     */
    public static SkeletonKind skeletonKind(EsmRace race, boolean female) {
        if (race != null && race.beast()) {
            return SkeletonKind.BEAST;
        }
        return female ? SkeletonKind.FEMALE : SkeletonKind.MALE;
    }

    /** Base skeleton mesh for the kind, as the mannequin ships it today. */
    public static String skeletonBasePath(SkeletonKind kind) {
        if (kind == null) {
            return "meshes/base_anim.nif";
        }
        return switch (kind) {
            case BEAST -> "meshes/base_animkna.nif";
            case FEMALE -> "meshes/base_anim_female.nif";
            case MALE -> "meshes/base_anim.nif";
        };
    }
}
