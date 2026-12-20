package io.github.jvmmw.luasvc;

import io.github.jvmmw.lua.SettingsBindings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory {@link SettingsBindings.Store} factory for Lua storage
 * sections.
 *
 * <p>DIFFERS (relocation): the research slice proposed this file under
 * {@code io.github.jvmmw.lua}; that tree was frozen read-only when the
 * parent staged Batch 3, so the store lives in {@code luasvc} and is
 * consumed through the public {@code Store} seam only. Callback and
 * listener machinery upstream ({@code Section::runCallbacks},
 * {@code storage.cpp:54-84}) has no engine crossing and is not
 * reproduced; {@code subscribe} stays SKIPPED as documented on
 * {@link SettingsBindings}.</p>
 *
 * <p>Single-thread confinement: the store is unsynchronized, written
 * from the one Lua thread like upstream {@code LuaStorage}.</p>
 */
public final class LuaSectionStores {

    private LuaSectionStores() {
    }

    /** Fresh global-side store (see {@link #globalStore()}). */
    public static InMemoryStore globalStore() {
        return new InMemoryStore();
    }

    /** Fresh player-side store (see {@link #playerStore()}). */
    public static InMemoryStore playerStore() {
        return new InMemoryStore();
    }

    /**
     * One storage side: insertion-ordered sections of key/value pairs
     * plus per-section life times. Mirrors the {@code Section} value
     * operations of {@code components/lua/storage.cpp} @ f4bec41.
     */
    public static final class InMemoryStore implements SettingsBindings.Store {
        private final LinkedHashMap<String, LinkedHashMap<String, Object>> sections = new LinkedHashMap<>();
        private final Map<String, Integer> lifeTimes = new LinkedHashMap<>();

        public InMemoryStore() {
        }

        // OpenMW components/lua/storage.hpp:127-131 @ f4bec41
        // (checkIfActive always passes; this side is always active).
        @Override
        public boolean active() {
            return true;
        }

        // OpenMW components/lua/storage.cpp:44-52 @ f4bec41
        // (Section::get; empty value when absent, null here).
        @Override
        public Object get(String section, String key) {
            Map<String, Object> values = sections.get(section);
            return values == null ? null : values.get(key);
        }

        // OpenMW components/lua/storage.cpp:86-101 @ f4bec41
        // (Section::set; nil value erases the key).
        @Override
        public void set(String section, String key, Object value) {
            if (value == null) {
                Map<String, Object> values = sections.get(section);
                if (values != null) {
                    values.remove(key);
                }
                return;
            }
            sections.computeIfAbsent(section, name -> new LinkedHashMap<>()).put(key, value);
        }

        // OpenMW components/lua/storage.cpp:118-125 @ f4bec41
        // (Section::asTable; a copy, like getCopy per value).
        @Override
        public Map<String, Object> sectionValues(String section) {
            Map<String, Object> values = sections.get(section);
            return values == null ? new LinkedHashMap<>() : new LinkedHashMap<>(values);
        }

        // OpenMW components/lua/storage.cpp:316-323 @ f4bec41
        // (getAllSections keys, copied).
        @Override
        public List<String> sectionNames() {
            return new ArrayList<>(sections.keySet());
        }

        // OpenMW components/lua/storage.cpp:103-116 @ f4bec41
        // (Section::setAll via reset; null clears upstream).
        @Override
        public void reset(String section, Map<String, Object> values) {
            if (values == null) {
                sections.remove(section);
                return;
            }
            sections.put(section, new LinkedHashMap<>(values));
        }

        // OpenMW components/lua/storage.hpp:84-109 @ f4bec41
        // (LifeTime default Persistent = 0).
        @Override
        public int lifeTime(String section) {
            return lifeTimes.getOrDefault(section, SettingsBindings.LIFE_TIME_PERSISTENT);
        }

        // OpenMW components/lua/storage.cpp:159-163 @ f4bec41
        // (Section::setLifeTime; SectionView caller checks read-only).
        @Override
        public void setLifeTime(String section, int lifeTime) {
            lifeTimes.put(section, lifeTime);
        }
    }
}
