package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Picks the INFO line a speaker would say for a DIAL topic: filters
 * and SCVR conditions decide eligibility, and the best eligible
 * line wins by specificity (matching filters plus passed conditions).
 */
public final class DialogueSelect {
    /** Symptoms of identity, state, and surroundings for one speaker. */
    public static final class Snapshot {
        public String actorId = "";
        public String actorRace = "";
        public String actorClass = "";
        public String actorFaction = "";
        public int actorGender = -1;
        public int actorLevel;
        public int actorDisposition = 50;
        public int actorRank = -1;
        public int actorReputation;
        public int aiHello = -1;
        public int aiFight = -1;
        public int aiFlee = -1;
        public int aiAlarm = -1;
        public String cell = "";
        public String playerRace = "";
        public String playerFaction = "";
        public int playerGender = -1;
        public int playerLevel = 1;
        public int playerReputation = 0;
        public int playerFactionRank = -1;
        public int playerHealth = -1;
        public int playerHealthPercent = -1;
        public int playerMagicka = -1;
        public int playerFatigue = -1;
        public boolean talkedToActor;
        /** Lowercase quest id to stage. */
        public final Map<String, Integer> journal = new HashMap<>();
        /** Lowercase name to value. */
        public final Map<String, Float> globals = new HashMap<>();
        /** Lowercase item id to count. */
        public final Map<String, Integer> inventory = new HashMap<>();
        /** Lowercase stat or skill name to value. */
        public final Map<String, Integer> playerStats = new HashMap<>();
    }

    private static final String[] STAT_KEYS = {
        "strength", "block", "armorer", "medium armor", "heavy armor",
        "blunt weapon", "long blade", "axe", "spear", "athletics",
        "enchant", "destruction", "alteration", "illusion", "conjuration",
        "mysticism", "restoration", "alchemy", "unarmored", "security",
        "sneak", "acrobatics", "light armor", "short blade", "marksman",
        "mercantile", "speechcraft", "hand-to-hand"
    };

    private static final String[] ATTRIBUTE_KEYS = {
        "intelligence", "willpower", "agility", "speed", "endurance",
        "personality", "luck"
    };

    private DialogueSelect() {
    }

    public static boolean eligible(EsmDialInfo info, Snapshot s) {
        return score(info, s) >= 0;
    }

    public static int score(EsmDialInfo info, Snapshot s) {
        if (info == null || s == null) {
            return -1;
        }
        if (info.factionLess && !isEmpty(s.actorFaction)) {
            return -1;
        }
        if (!filterMatches(info.actor, s.actorId)
            || !filterMatches(info.race, s.actorRace)
            || !filterMatches(info.classId, s.actorClass)
            || !filterMatches(info.faction, s.actorFaction)
            || !filterMatches(info.pcFaction, s.playerFaction)
            || !filterMatches(info.cell, s.cell)) {
            return -1;
        }
        if (info.gender >= 0 && info.gender != s.actorGender) {
            return -1;
        }
        if (info.disposition > 0 && s.actorDisposition < info.disposition) {
            return -1;
        }
        if (info.rank >= 0 && s.actorRank >= 0 && s.actorRank < info.rank) {
            return -1;
        }
        if (info.pcRank >= 0 && s.playerFactionRank >= 0
            && s.playerFactionRank < info.pcRank) {
            return -1;
        }
        int result = filterScore(info);
        for (EsmDialCondition condition : info.conditions) {
            Boolean passed = evaluate(condition, s);
            if (Boolean.FALSE.equals(passed)) {
                return -1;
            }
            if (Boolean.TRUE.equals(passed)) {
                result++;
            }
        }
        return result;
    }

    public static EsmDialInfo best(EsmDial dial, Snapshot s) {
        if (dial == null) {
            return null;
        }
        EsmDialInfo best = null;
        int bestScore = -1;
        for (EsmDialInfo info : dial.infos) {
            int candidate = score(info, s);
            if (candidate > bestScore) {
                bestScore = candidate;
                best = info;
            }
        }
        return best;
    }

    public static EsmDialInfo greeting(Map<String, EsmDial> dials, Snapshot s) {
        if (dials == null) {
            return null;
        }
        EsmDial named = dials.get("greeting");
        if (named != null) {
            return best(named, s);
        }
        for (EsmDial dial : dials.values()) {
            if (dial != null && dial.type == EsmDial.TYPE_GREETING) {
                EsmDialInfo line = best(dial, s);
                if (line != null) {
                    return line;
                }
            }
        }
        return null;
    }

    public static List<EsmDial> offeredTopics(Map<String, EsmDial> dials, Snapshot s) {
        List<EsmDial> result = new ArrayList<>();
        if (dials == null) {
            return result;
        }
        for (EsmDial dial : dials.values()) {
            if (dial != null && dial.type == EsmDial.TYPE_TOPIC
                && best(dial, s) != null) {
                result.add(dial);
            }
        }
        return result;
    }

    private static int filterScore(EsmDialInfo info) {
        int result = 0;
        if (!isEmpty(info.actor)) {
            result++;
        }
        if (!isEmpty(info.race)) {
            result++;
        }
        if (!isEmpty(info.classId)) {
            result++;
        }
        if (!isEmpty(info.faction)) {
            result++;
        }
        if (!isEmpty(info.pcFaction)) {
            result++;
        }
        if (!isEmpty(info.cell)) {
            result++;
        }
        if (info.factionLess) {
            result++;
        }
        return result;
    }

    private static boolean filterMatches(String filter, String actual) {
        return isEmpty(filter) || filter.equalsIgnoreCase(actual == null ? "" : actual);
    }

    private static Boolean evaluate(EsmDialCondition condition, Snapshot s) {
        Double actual = actualValue(condition, s);
        if (actual == null) {
            return null;
        }
        double expected = condition.value;
        switch (condition.comparison) {
            case '0':
                return actual == expected;
            case '1':
                return actual != expected;
            case '2':
                return actual > expected;
            case '3':
                return actual >= expected;
            case '4':
                return actual < expected;
            case '5':
                return actual <= expected;
            default:
                return null;
        }
    }

    private static Double actualValue(EsmDialCondition condition, Snapshot s) {
        String variable = condition.variable == null ? "" : condition.variable;
        String key = variable.toLowerCase(Locale.ROOT);
        switch (condition.function) {
            case 0:
            case 1:
            case 4:
            case 39:
            case 42:
            case 48:
            case 49:
            case 50:
            case 59:
            case 62:
            case 66:
            case 71:
            case 75:
            case 84:
                return null;
            case 2:
                if (!variable.isEmpty() && !variable.equalsIgnoreCase(s.actorFaction)) {
                    return null;
                }
                return s.actorRank < 0 ? null : (double) s.actorRank;
            case 3:
                return (double) s.actorReputation;
            case 5:
                return (double) s.playerReputation;
            case 6:
                return (double) s.playerLevel;
            case 7:
                return s.playerHealthPercent < 0 ? null : (double) s.playerHealthPercent;
            case 8:
                return s.playerMagicka < 0 ? null : (double) s.playerMagicka;
            case 9:
                return s.playerFatigue < 0 ? null : (double) s.playerFatigue;
            case 38:
                return s.playerGender < 0 ? null : (double) s.playerGender;
            case 40:
            case 41:
            case 43:
            case 58:
            case 60:
            case 72:
            case 73:
                return 0.0;
            case 44:
                if (s.actorGender < 0 || s.playerGender < 0) {
                    return null;
                }
                return s.actorGender == s.playerGender ? 1.0 : 0.0;
            case 45:
                if (isEmpty(s.playerRace)) {
                    return null;
                }
                String actorRace = s.actorRace == null ? "" : s.actorRace;
                return s.playerRace.equalsIgnoreCase(actorRace) ? 1.0 : 0.0;
            case 46:
                return equalsIgnoreCase(s.actorFaction, s.playerFaction) ? 1.0 : 0.0;
            case 47:
                if (s.actorRank < 0 || s.playerFactionRank < 0) {
                    return null;
                }
                return (double) (s.actorRank - s.playerFactionRank);
            case 61:
                return (double) s.actorLevel;
            case 63:
                return s.talkedToActor ? 1.0 : 0.0;
            case 64:
                return s.playerHealth < 0 ? null : (double) s.playerHealth;
            case 65:
                return variable.equalsIgnoreCase(s.actorId) ? 1.0 : 0.0;
            case 67:
                return s.aiFight < 0 ? null : (double) s.aiFight;
            case 68:
                return s.aiHello < 0 ? null : (double) s.aiHello;
            case 69:
                return s.aiAlarm < 0 ? null : (double) s.aiAlarm;
            case 70:
                return s.aiFlee < 0 ? null : (double) s.aiFlee;
            case 74:
                return (double) s.globals.getOrDefault(key, 0f);
            case 76:
                return (double) s.journal.getOrDefault(key, 0);
            case 77:
                return (double) s.inventory.getOrDefault(key, 0);
            case 78:
                return variable.equalsIgnoreCase(s.actorId) ? 0.0 : null;
            case 79:
                return variable.equalsIgnoreCase(s.actorId) ? 0.0 : 1.0;
            case 80:
                return equalsIgnoreCase(s.actorFaction, variable) ? 0.0 : 1.0;
            case 81:
                return equalsIgnoreCase(s.actorClass, variable) ? 0.0 : 1.0;
            case 82:
                return equalsIgnoreCase(s.actorRace, variable) ? 0.0 : 1.0;
            case 83:
                return equalsIgnoreCase(s.cell, variable) ? 0.0 : 1.0;
            default:
                if (condition.function >= 10 && condition.function <= 37) {
                    return statValue(s, STAT_KEYS[condition.function - 10]);
                }
                if (condition.function >= 51 && condition.function <= 57) {
                    return statValue(s, ATTRIBUTE_KEYS[condition.function - 51]);
                }
                return null;
        }
    }

    private static Double statValue(Snapshot s, String key) {
        Integer value = s.playerStats.get(key);
        return value == null ? null : (double) value;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        String a = left == null ? "" : left;
        String b = right == null ? "" : right;
        return a.equalsIgnoreCase(b);
    }
}
