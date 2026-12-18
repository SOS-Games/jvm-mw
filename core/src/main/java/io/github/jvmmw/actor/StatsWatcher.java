package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmClass;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Change-detection fan-out from OpenMW StatsWatcher (statswatcher.cpp
 * @ f4bec41): the integrator feeds a snapshot each frame and only
 * changed attributes, H/M/F pools, skills, level, and (for NPC
 * records) name/race/class reach listeners. The first update after
 * construction or {@link #forceUpdate()} emits everything. Drowning
 * visibility rides the listener in Java; OpenMW calls the window
 * manager directly (statswatcher.cpp:79-84 @ f4bec41).
 */
public final class StatsWatcher {
    /** GMST fHoldBreathTime (statswatcher.cpp:70-74 @ f4bec41), vanilla value. */
    public static final float F_HOLD_BREATH_TIME = 20f;

    /** A dynamic-stat pair as OpenMW DynamicStat carries it (stat.hpp). */
    public record DynamicStat(float current, float modified) {
    }

    /** NPC identity inputs, null for creatures (statswatcher.cpp:103-137 @ f4bec41). */
    public record Identity(String name, String raceId, String raceName,
                           String classId, String className, EsmClass clazz) {
    }

    /** Mirrors StatsListener (statswatcher.hpp:16-28 @ f4bec41); every hook defaults to a no-op. */
    public interface StatsListener {
        // statswatcher.hpp:22 @ f4bec41.
        default void setAttribute(int attributeIndex, AttributeValue value) {
        }

        // statswatcher.hpp:23 @ f4bec41.
        default void setValue(String id, DynamicStat value) {
        }

        // statswatcher.hpp:24 @ f4bec41.
        default void setValue(String id, String value) {
        }

        // statswatcher.hpp:25 @ f4bec41.
        default void setValue(String id, int value) {
        }

        // statswatcher.hpp:26 @ f4bec41.
        default void setValue(int skillIndex, SkillValue value) {
        }

        // statswatcher.hpp:27 @ f4bec41.
        default void configureSkills(List<Integer> major, List<Integer> minor) {
        }

        // statswatcher.cpp:79 @ f4bec41 (WindowManager in OpenMW).
        default void setDrowningBarVisibility(boolean visible) {
        }

        // statswatcher.cpp:83 @ f4bec41 (WindowManager in OpenMW).
        default void setDrowningTimeLeft(float timeLeft, float holdBreathTime) {
        }
    }

    private final Set<StatsListener> listeners = new LinkedHashSet<>();
    private Object watched;
    // Last-sent pool triples {base, modifier, damage} per attribute.
    private final float[][] watchedAttributes = new float[ActorStats.ATTRIBUTE_COUNT][3];
    // Last-sent pool triples plus progress per skill.
    private final float[][] watchedSkills = new float[ActorStats.SKILL_COUNT][4];
    private DynamicStat watchedHealth = new DynamicStat(0f, 0f);
    private DynamicStat watchedMagicka = new DynamicStat(0f, 0f);
    private DynamicStat watchedFatigue = new DynamicStat(0f, 0f);
    private String watchedName = "";
    private String watchedRace;
    private String watchedClass;
    private int watchedLevel;
    private float watchedTimeToStartDrowning;
    private boolean watchedStatsEmpty;

    // statswatcher.cpp:20-25 @ f4bec41.
    public StatsWatcher() {
        watchedLevel = -1;
        watchedTimeToStartDrowning = -1f;
        watchedStatsEmpty = true;
    }

    // statswatcher.cpp:27-30 @ f4bec41 (watchActor): the token only
    // marks presence; snapshot pools arrive with each update call.
    public void watchActor(Object actor) {
        watched = actor;
    }

    public Object getWatchedActor() {
        return watched;
    }

    // statswatcher.hpp:70 @ f4bec41 (forceUpdate).
    public void forceUpdate() {
        watchedStatsEmpty = true;
    }

    // statswatcher.cpp:143-146 @ f4bec41.
    public void addListener(StatsListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    // statswatcher.cpp:148-151 @ f4bec41.
    public void removeListener(StatsListener listener) {
        listeners.remove(listener);
    }

    /**
     * statswatcher.cpp:32-141 @ f4bec41 (update). Pools and skills
     * come from {@code stats}; H/M/F pairs from {@code vitals}
     * (current over base+bonus maximum); level and breath time are
     * scalars the integrator owns. A null snapshot or no watched
     * actor emits nothing, mirroring the isEmpty guard at :34.
     */
    public void update(ActorStats stats, ActorVitals vitals, float timeToStartDrowning,
                       int level, Identity identity) {
        if (watched == null || stats == null) {
            return;
        }
        for (int i = 0; i < ActorStats.ATTRIBUTE_COUNT; i++) {
            AttributeValue value = stats.attributes[i];
            if (attributeChanged(i, value) || watchedStatsEmpty) {
                storeAttribute(i, value);
                fireAttribute(i, value);
            }
        }
        if (vitals != null) {
            DynamicStat health = new DynamicStat(vitals.health, vitals.maxHealth());
            if (!health.equals(watchedHealth) || watchedStatsEmpty) {
                watchedHealth = health;
                fireValue("HBar", health);
            }
            DynamicStat magicka = new DynamicStat(vitals.magicka, vitals.maxMagicka());
            if (!magicka.equals(watchedMagicka) || watchedStatsEmpty) {
                watchedMagicka = magicka;
                fireValue("MBar", magicka);
            }
            DynamicStat fatigue = new DynamicStat(vitals.fatigue, vitals.maxFatigue());
            if (!fatigue.equals(watchedFatigue) || watchedStatsEmpty) {
                watchedFatigue = fatigue;
                fireValue("FBar", fatigue);
            }
        }
        float timeToDrown = timeToStartDrowning;
        if (timeToDrown != watchedTimeToStartDrowning) {
            watchedTimeToStartDrowning = timeToDrown;
            // statswatcher.cpp:78 @ f4bec41: -1.0 is the init sentinel.
            if (timeToDrown >= F_HOLD_BREATH_TIME || timeToDrown == -1.0f) {
                for (StatsListener listener : listeners) {
                    listener.setDrowningBarVisibility(false);
                }
            } else {
                for (StatsListener listener : listeners) {
                    listener.setDrowningBarVisibility(true);
                    listener.setDrowningTimeLeft(timeToDrown, F_HOLD_BREATH_TIME);
                }
            }
        }
        for (int i = 0; i < ActorStats.SKILL_COUNT; i++) {
            SkillValue value = stats.skills[i];
            if (skillChanged(i, value) || watchedStatsEmpty) {
                storeSkill(i, value);
                fireSkill(i, value);
            }
        }
        if (level != watchedLevel || watchedStatsEmpty) {
            watchedLevel = level;
            fireValue("level", level);
        }
        if (identity != null) {
            if (!sameText(identity.name(), watchedName) || watchedStatsEmpty) {
                watchedName = identity.name();
                fireValue("name", identity.name());
            }
            if (!sameId(identity.raceId(), watchedRace) || watchedStatsEmpty) {
                watchedRace = identity.raceId();
                fireValue("race", identity.raceName());
            }
            if (!sameId(identity.classId(), watchedClass) || watchedStatsEmpty) {
                watchedClass = identity.classId();
                fireValue("class", identity.className());
                List<Integer> major = new ArrayList<>();
                List<Integer> minor = new ArrayList<>();
                // statswatcher.cpp:126-136 @ f4bec41: pairs are
                // [minor, major] in EsmClass.skillPairs order.
                if (identity.clazz() != null) {
                    for (int[] pair : identity.clazz().skillPairs) {
                        minor.add(pair[0]);
                        major.add(pair[1]);
                    }
                }
                fireConfigureSkills(major, minor);
            }
        }
        watchedStatsEmpty = false;
    }

    // statswatcher.cpp:153-157 @ f4bec41.
    private void fireAttribute(int attributeIndex, AttributeValue value) {
        for (StatsListener listener : listeners) {
            listener.setAttribute(attributeIndex, value);
        }
    }

    // statswatcher.cpp:159-163 @ f4bec41.
    private void fireSkill(int skillIndex, SkillValue value) {
        for (StatsListener listener : listeners) {
            listener.setValue(skillIndex, value);
        }
    }

    // statswatcher.cpp:165-169 @ f4bec41.
    private void fireValue(String id, DynamicStat value) {
        for (StatsListener listener : listeners) {
            listener.setValue(id, value);
        }
    }

    // statswatcher.cpp:171-175 @ f4bec41.
    private void fireValue(String id, String value) {
        for (StatsListener listener : listeners) {
            listener.setValue(id, value);
        }
    }

    // statswatcher.cpp:177-181 @ f4bec41.
    private void fireValue(String id, int value) {
        for (StatsListener listener : listeners) {
            listener.setValue(id, value);
        }
    }

    // statswatcher.cpp:183-187 @ f4bec41.
    private void fireConfigureSkills(List<Integer> major, List<Integer> minor) {
        for (StatsListener listener : listeners) {
            listener.configureSkills(major, minor);
        }
    }

    private boolean attributeChanged(int i, AttributeValue value) {
        float[] stored = watchedAttributes[i];
        return stored[0] != value.getBase() || stored[1] != value.getModifier()
            || stored[2] != value.getDamage();
    }

    private void storeAttribute(int i, AttributeValue value) {
        watchedAttributes[i][0] = value.getBase();
        watchedAttributes[i][1] = value.getModifier();
        watchedAttributes[i][2] = value.getDamage();
    }

    private boolean skillChanged(int i, SkillValue value) {
        float[] stored = watchedSkills[i];
        return stored[0] != value.getBase() || stored[1] != value.getModifier()
            || stored[2] != value.getDamage() || stored[3] != value.getProgress();
    }

    private void storeSkill(int i, SkillValue value) {
        watchedSkills[i][0] = value.getBase();
        watchedSkills[i][1] = value.getModifier();
        watchedSkills[i][2] = value.getDamage();
        watchedSkills[i][3] = value.getProgress();
    }

    private static boolean sameText(String first, String second) {
        return first == null ? second == null : first.equals(second);
    }

    private static boolean sameId(String first, String second) {
        if (first == null || second == null) {
            return first == second;
        }
        return first.equalsIgnoreCase(second);
    }
}
