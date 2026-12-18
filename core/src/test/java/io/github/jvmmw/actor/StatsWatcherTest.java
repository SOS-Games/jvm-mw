package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmClass;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** StatsWatcher change detection: first pass, silence, drowning, class derivation. */
class StatsWatcherTest {
    private static final class Recorder implements StatsWatcher.StatsListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void setAttribute(int index, AttributeValue value) {
            events.add("attr" + index + "=" + (int) value.getModified());
        }

        @Override
        public void setValue(String id, StatsWatcher.DynamicStat value) {
            events.add(id + "=" + (int) value.current() + "/" + (int) value.modified());
        }

        @Override
        public void setValue(String id, String value) {
            events.add(id + "=" + value);
        }

        @Override
        public void setValue(String id, int value) {
            events.add(id + "=" + value);
        }

        @Override
        public void setValue(int skillIndex, SkillValue value) {
            events.add("skill" + skillIndex + "=" + (int) value.getModified());
        }

        @Override
        public void configureSkills(List<Integer> major, List<Integer> minor) {
            events.add("configure major=" + major + " minor=" + minor);
        }

        @Override
        public void setDrowningBarVisibility(boolean visible) {
            events.add(visible ? "drown shown" : "drown hidden");
        }

        @Override
        public void setDrowningTimeLeft(float timeLeft, float holdBreathTime) {
            events.add("drown left=" + timeLeft + "/" + holdBreathTime);
        }
    }

    private static ActorStats filledStats() {
        ActorStats stats = ActorStats.empty(true);
        for (int i = 0; i < ActorStats.ATTRIBUTE_COUNT; i++) {
            stats.attributes[i].setBase(40);
        }
        for (int i = 0; i < ActorStats.SKILL_COUNT; i++) {
            stats.skills[i].setBase(5);
        }
        return stats;
    }

    private static EsmClass classWithPairs(int[][] pairs) {
        EsmClass clazz = new EsmClass();
        for (int i = 0; i < pairs.length && i < clazz.skillPairs.length; i++) {
            clazz.skillPairs[i][0] = pairs[i][0];
            clazz.skillPairs[i][1] = pairs[i][1];
        }
        return clazz;
    }

    private static StatsWatcher.Identity identity(EsmClass clazz) {
        return new StatsWatcher.Identity("Arya", "nord", "Nord", "warrior", "Warrior", clazz);
    }

    // statswatcher.cpp:32-141 @ f4bec41: mWatchedStatsEmpty starts
    // true, so the first pass emits every attribute, pool, skill,
    // the level, and the identity (8 + 3 + 27 + 1 + race/class/name
    // + configure = 43 events with breath at the -1 sentinel).
    @Test
    void firstPassEmitsEverything() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        watcher.watchActor("player");
        EsmClass clazz = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(filledStats(), ActorVitals.person(), -1f, 1, identity(clazz));
        assertEquals(43, recorder.events.size());
        assertTrue(recorder.events.contains("attr0=40"));
        assertTrue(recorder.events.contains("HBar=100/100"));
        assertTrue(recorder.events.contains("MBar=100/100"));
        assertTrue(recorder.events.contains("FBar=150/150"));
        assertTrue(recorder.events.contains("skill26=5"));
        assertTrue(recorder.events.contains("level=1"));
        assertTrue(recorder.events.contains("name=Arya"));
        assertTrue(recorder.events.contains("race=Nord"));
        assertTrue(recorder.events.contains("class=Warrior"));
        // statswatcher.cpp:130-136: pairs are [minor, major].
        assertTrue(recorder.events.contains("configure major=[1, 3, 5, 7, 9] minor=[0, 2, 4, 6, 8]"));
    }

    @Test
    void unchangedIsSilent() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        watcher.watchActor("player");
        ActorStats stats = filledStats();
        ActorVitals vitals = ActorVitals.person();
        EsmClass clazz = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        recorder.events.clear();
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertEquals(List.of(), recorder.events);
    }

    @Test
    void singleSkillChangeEmitsOnlyThatSkill() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        watcher.watchActor("player");
        ActorStats stats = filledStats();
        ActorVitals vitals = ActorVitals.person();
        EsmClass clazz = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        recorder.events.clear();
        stats.skills[3].setBase(6);
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertEquals(List.of("skill3=6"), recorder.events);
        recorder.events.clear();
        stats.skills[3].setProgress(0.5f);
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertEquals(List.of("skill3=6"), recorder.events);
    }

    // statswatcher.cpp:66-85 @ f4bec41: hidden at the -1 sentinel
    // and at/over fHoldBreathTime (20); shown below. The watcher's
    // -1 init means a first -1 emits no drowning event at all.
    @Test
    void drowningVisibility() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        watcher.watchActor("player");
        ActorStats stats = filledStats();
        ActorVitals vitals = ActorVitals.person();
        EsmClass clazz = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertTrue(recorder.events.stream().noneMatch(e -> e.startsWith("drown")));
        recorder.events.clear();
        watcher.update(stats, vitals, 10f, 1, identity(clazz));
        assertEquals(List.of("drown shown", "drown left=10.0/20.0"), recorder.events);
        recorder.events.clear();
        watcher.update(stats, vitals, 20f, 1, identity(clazz));
        assertEquals(List.of("drown hidden"), recorder.events);
        recorder.events.clear();
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertEquals(List.of("drown hidden"), recorder.events);
        recorder.events.clear();
        watcher.update(stats, vitals, -1f, 1, identity(clazz));
        assertEquals(List.of(), recorder.events);
    }

    // statswatcher.cpp:120-137 @ f4bec41: a class change re-derives
    // major/minor from the new class pairs ([minor, major] order).
    @Test
    void classChangeDerivesSkills() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        watcher.watchActor("player");
        ActorStats stats = filledStats();
        ActorVitals vitals = ActorVitals.person();
        EsmClass first = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(stats, vitals, -1f, 1, identity(first));
        recorder.events.clear();
        EsmClass second = classWithPairs(new int[][] {{10, 11}, {12, 13}, {14, 15}, {16, 17}, {18, 19}});
        StatsWatcher.Identity mage = new StatsWatcher.Identity(
            "Arya", "nord", "Nord", "mage", "Mage", second);
        watcher.update(stats, vitals, -1f, 1, mage);
        assertEquals(List.of("class=Mage",
            "configure major=[11, 13, 15, 17, 19] minor=[10, 12, 14, 16, 18]"), recorder.events);
    }

    @Test
    void noWatchedActorIsSilent() {
        Recorder recorder = new Recorder();
        StatsWatcher watcher = new StatsWatcher();
        watcher.addListener(recorder);
        EsmClass clazz = classWithPairs(new int[][] {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {8, 9}});
        watcher.update(filledStats(), ActorVitals.person(), 5f, 3, identity(clazz));
        assertEquals(List.of(), recorder.events);
    }
}
