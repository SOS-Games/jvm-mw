package io.github.jvmmw.settings;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Layered settings store mirroring {@code Settings::Manager}
 * ({@code components/settings/settings.cpp} @ f4bec41): user map
 * over defaults map, {@code getString} user→default→throw,
 * strict-bool reads ({@code ciEqual "true"}, tighter than
 * DebugVars leniency), throwing number parses, no-op-if-equal
 * setters that record pending changes. Typed setters apply the
 * catalog sanitizer first (upstream sanitizes in the
 * {@code SettingValue} wrapper, {@code settingvalue.hpp:406-424});
 * raw {@code setString} never sanitizes, as upstream Manager.
 * Uncatalogued user keys round-trip unsanitized.
 *
 * <p>Parameter order follows upstream {@code (setting, category)}
 * for get/set. Java exception mapping: missing setting →
 * {@link IllegalStateException} (upstream runtime_error); bad
 * number → {@link NumberFormatException} with the upstream
 * message text; vector parse fails like upstream runtime_error.
 * Float serialization uses {@link Float#toString} (cosmetic string
 * differences from C++ streams, e.g. {@code 7168.0} vs {@code 7168};
 * values parse identically). The initialized-completeness throw in
 * upstream {@code load} ({@code settings.cpp:188-190}) has no Java
 * analog (no static SettingValues in slice 1); {@link #recordInit}
 * only tracks the set.
 */
public final class SettingsStore {
    /** (category, setting) key, sorted category-first like upstream. */
    public record SettingKey(String category, String setting) implements Comparable<SettingKey> {
        public SettingKey {
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(setting, "setting");
        }

        @Override
        public int compareTo(SettingKey other) {
            int byCategory = category.compareTo(other.category);
            return byCategory != 0 ? byCategory : setting.compareTo(other.setting);
        }
    }

    private final SettingsCatalog catalog;
    private final Map<SettingKey, String> defaults = new LinkedHashMap<>();
    private final Map<SettingKey, String> user = new LinkedHashMap<>();
    private final TreeSet<SettingKey> changed = new TreeSet<>();
    private final TreeSet<SettingKey> initialized = new TreeSet<>();

    /** Store with catalog defaults only. */
    public SettingsStore(SettingsCatalog catalog) {
        this(catalog, Map.of());
    }

    /**
     * Store with catalog defaults plus per-key default overrides
     * (integrator seeds bound DebugVars statics here, e.g. music
     * volume stays the tuned 0.24 instead of the cfg 0.5).
     */
    public SettingsStore(SettingsCatalog catalog, Map<SettingKey, String> defaultOverrides) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        for (SettingsCatalog.Entry entry : catalog.entries()) {
            defaults.put(entry.key(), entry.defaultValue());
        }
        if (defaultOverrides != null) {
            defaults.putAll(defaultOverrides);
        }
    }

    public SettingsCatalog catalog() {
        return catalog;
    }

    /** Unmodifiable copy of the user map (written values only). */
    public Map<SettingKey, String> userSettings() {
        return Map.copyOf(user);
    }

    /** Unmodifiable copy of the defaults map (catalog + overrides). */
    public Map<SettingKey, String> defaultSettings() {
        return Map.copyOf(defaults);
    }

    // OpenMW settings.cpp:127-134 @ f4bec41 (clear; Java has no
    // StaticValues layer to clear).
    public void clear() {
        initialized.clear();
        defaults.clear();
        user.clear();
        changed.clear();
    }

    /**
     * Loads the user file when present (upstream
     * {@code settings.cpp:181-183} @ f4bec41 layering simplified:
     * catalog replaces defaults.bin + additional-defaults files).
     * The user map and pending set restart empty; duplicates fail
     * via the parser. Missing file leaves an empty user map.
     */
    public void load(Path userFile) throws IOException {
        user.clear();
        changed.clear();
        if (userFile != null && Files.exists(userFile)) {
            SettingsFileParser.loadSettingsFile(userFile, user, false);
        }
    }

    /**
     * Layers openmw.cfg section values under the user file without
     * clearing (settings.cpp:165-183 @ f4bec41 layering shape; the
     * Java carrier reads the user cfg directly). Missing file is a
     * quiet no-op.
     */
    public boolean loadLayeredCfg(Path cfgFile) {
        if (cfgFile == null || !Files.isRegularFile(cfgFile)) {
            return false;
        }
        try {
            SettingsFileParser.loadLayeredCfg(cfgFile, user);
            return true;
        } catch (IOException e) {
            System.err.println("openmw.cfg load failed: " + e.getMessage());
            return false;
        }
    }

    /** settings.cfg layered over earlier values (no clear). */
    public void loadSettingsCfg(Path userFile) throws IOException {
        if (userFile != null && Files.exists(userFile)) {
            SettingsFileParser.loadSettingsFile(userFile, user, true);
        }
    }

    // OpenMW settings.cpp:195-199 @ f4bec41 (saveUser).
    public void saveUser(Path file) throws IOException {
        SettingsFileParser.saveSettingsFile(file, user, catalog);
    }

    // OpenMW settings.cpp:201-214 @ f4bec41 (user → default → throw).
    public String getString(String setting, String category) {
        String value = user.get(new SettingKey(category, setting));
        if (value != null) {
            return value;
        }
        value = defaults.get(new SettingKey(category, setting));
        if (value != null) {
            return value;
        }
        throw new IllegalStateException("Trying to retrieve a non-existing setting: [" + category + "] "
                + setting + ".\nMake sure the defaults.bin file was properly installed.");
    }

    /** User value if set, else null (never falls back to defaults). */
    public String getUserString(String setting, String category) {
        return user.get(new SettingKey(category, setting));
    }

    // OpenMW settings.cpp:216-230 @ f4bec41: comma-split + trim;
    // empty value reads as empty list.
    public List<String> getStringArray(String setting, String category) {
        String value = getString(setting, category);
        List<String> values = new ArrayList<>();
        if (value.isEmpty()) {
            return values;
        }
        int start = 0;
        while (true) {
            int comma = value.indexOf(',', start);
            String item = comma < 0 ? value.substring(start) : value.substring(start, comma);
            values.add(SettingsFileParser.trim(item));
            if (comma < 0) {
                break;
            }
            start = comma + 1;
        }
        return values;
    }

    // OpenMW settings.cpp:232-270 + :28-83 @ f4bec41 (throwing
    // parses; message text preserved). getLong covers uint64/size/
    // unsigned parses via unsigned parsing into signed bits.
    public int getInt(String setting, String category) {
        String value = getString(setting, category);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw parseFailure(value, setting, category);
        }
    }

    public long getLong(String setting, String category) {
        String value = getString(setting, category);
        try {
            return Long.parseUnsignedLong(value);
        } catch (NumberFormatException e) {
            throw parseFailure(value, setting, category);
        }
    }

    public float getFloat(String setting, String category) {
        String value = getString(setting, category);
        try {
            return Float.parseFloat(value);
        } catch (NumberFormatException e) {
            throw parseFailure(value, setting, category);
        }
    }

    public double getDouble(String setting, String category) {
        String value = getString(setting, category);
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw parseFailure(value, setting, category);
        }
    }

    private static NumberFormatException parseFailure(String value, String setting, String category) {
        return new NumberFormatException("Failed to parse number from setting [" + category + "] "
                + setting + " value \"" + value + "\"");
    }

    // OpenMW settings.cpp:272-276 @ f4bec41: ciEqual(value, "true").
    public boolean getBool(String setting, String category) {
        return getString(setting, category).equalsIgnoreCase("true");
    }

    // OpenMW settings.cpp:278-297 @ f4bec41 (whitespace-split pair).
    public float[] getVector2(String setting, String category) {
        String value = getString(setting, category);
        List<String> parts = splitWhitespace(value);
        if (parts.size() == 2) {
            try {
                return new float[] {Float.parseFloat(parts.get(0)), Float.parseFloat(parts.get(1))};
            } catch (NumberFormatException ignored) {
                // Falls through to the throw below, as upstream.
            }
        }
        throw new IllegalStateException("Can't parse 2d vector: " + value);
    }

    // OpenMW settings.cpp:299-319 @ f4bec41 (whitespace-split triple).
    public float[] getVector3(String setting, String category) {
        String value = getString(setting, category);
        List<String> parts = splitWhitespace(value);
        if (parts.size() == 3) {
            try {
                return new float[] {Float.parseFloat(parts.get(0)),
                        Float.parseFloat(parts.get(1)), Float.parseFloat(parts.get(2))};
            } catch (NumberFormatException ignored) {
                // Falls through to the throw below, as upstream.
            }
        }
        throw new IllegalStateException("Can't parse 3d vector: " + value);
    }

    private static List<String> splitWhitespace(String value) {
        List<String> parts = new ArrayList<>();
        int i = 0;
        int n = value.length();
        while (i < n) {
            while (i < n && SettingsFileParser.isSpace(value.charAt(i))) {
                i++;
            }
            if (i >= n) {
                break;
            }
            int start = i;
            while (i < n && !SettingsFileParser.isSpace(value.charAt(i))) {
                i++;
            }
            parts.add(value.substring(start, i));
        }
        return parts;
    }

    // OpenMW settings.cpp:321-335 @ f4bec41 (map core): equal user
    // value is a no-op (no pending mark); otherwise store + mark.
    // Absent key always stores + marks, even when equal to default.
    public void setString(String setting, String category, String value) {
        SettingKey key = new SettingKey(category, setting);
        String current = user.get(key);
        if (current != null && current.equals(value)) {
            return;
        }
        user.put(key, value);
        changed.add(key);
    }

    // OpenMW settings.cpp:337-354 @ f4bec41: trim items, comma-join.
    public void setStringArray(String setting, String category, List<String> value) {
        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < value.size(); i++) {
            if (i > 0) {
                joined.append(',');
            }
            joined.append(SettingsFileParser.trim(value.get(i)));
        }
        setString(setting, category, joined.toString());
    }

    // Typed setters (settings.cpp:356-401 @ f4bec41) with the
    // catalog sanitizer applied first where an entry exists
    // (Max/Clamp kinds, sanitizerimpl.cpp:19-79 @ f4bec41).
    public void setInt(String setting, String category, int value) {
        int sanitized = sanitizeInt(category, setting, value);
        setString(setting, category, Integer.toString(sanitized));
    }

    public void setLong(String setting, String category, long value) {
        setString(setting, category, Long.toUnsignedString(value));
    }

    public void setFloat(String setting, String category, float value) {
        float sanitized = sanitizeFloat(category, setting, value);
        setString(setting, category, Float.toString(sanitized));
    }

    public void setDouble(String setting, String category, double value) {
        double sanitized = sanitizeDouble(category, setting, value);
        setString(setting, category, Double.toString(sanitized));
    }

    // OpenMW settings.cpp:384-387 @ f4bec41: "true"/"false".
    public void setBool(String setting, String category, boolean value) {
        setString(setting, category, value ? "true" : "false");
    }

    // OpenMW settings.cpp:389-401 @ f4bec41: space-joined floats.
    public void setVector2(String setting, String category, float x, float y) {
        setString(setting, category, Float.toString(x) + " " + Float.toString(y));
    }

    public void setVector3(String setting, String category, float x, float y, float z) {
        setString(setting, category, Float.toString(x) + " " + Float.toString(y) + " " + Float.toString(z));
    }

    private int sanitizeInt(String category, String setting, int value) {
        SettingsCatalog.Entry entry = catalog.find(category, setting);
        if (entry == null) {
            return value;
        }
        return switch (entry.sanitizerKind()) {
            case MAX -> Math.max(value, (int) entry.sanitizerMin());
            case CLAMP -> Math.max((int) entry.sanitizerMin(),
                    Math.min((int) entry.sanitizerMax(), value));
            case NONE -> value;
        };
    }

    private float sanitizeFloat(String category, String setting, float value) {
        SettingsCatalog.Entry entry = catalog.find(category, setting);
        if (entry == null) {
            return value;
        }
        return switch (entry.sanitizerKind()) {
            case MAX -> Math.max(value, (float) entry.sanitizerMin());
            case CLAMP -> Math.max((float) entry.sanitizerMin(),
                    Math.min((float) entry.sanitizerMax(), value));
            case NONE -> value;
        };
    }

    private double sanitizeDouble(String category, String setting, double value) {
        SettingsCatalog.Entry entry = catalog.find(category, setting);
        if (entry == null) {
            return value;
        }
        return switch (entry.sanitizerKind()) {
            case MAX -> Math.max(value, entry.sanitizerMin());
            case CLAMP -> Math.max(entry.sanitizerMin(),
                    Math.min(entry.sanitizerMax(), value));
            case NONE -> value;
        };
    }

    // OpenMW settings.cpp:403-414 @ f4bec41 (both overloads).
    public TreeSet<SettingKey> getPendingChanges() {
        return new TreeSet<>(changed);
    }

    public TreeSet<SettingKey> getPendingChanges(Collection<SettingKey> filter) {
        TreeSet<SettingKey> intersection = new TreeSet<>(changed);
        intersection.retainAll(filter);
        return intersection;
    }

    // OpenMW settings.cpp:416-427 @ f4bec41 (both overloads).
    public void resetPendingChanges() {
        changed.clear();
    }

    public void resetPendingChanges(Collection<SettingKey> filter) {
        changed.removeAll(filter);
    }

    // OpenMW settings.cpp:514-517 @ f4bec41 (recordInit).
    public void recordInit(String setting, String category) {
        initialized.add(new SettingKey(category, setting));
    }

    public boolean isInitialized(String setting, String category) {
        return initialized.contains(new SettingKey(category, setting));
    }

    /** GUI/font size (12..18, default 16) for font consumers. */
    public int guiFontSize() {
        return getInt("font size", "GUI");
    }

    /** GUI scaling factor (0.5..8, default 1.0) for the stage viewport. */
    public float guiScalingFactor() {
        return getFloat("scaling factor", "GUI");
    }

    /** GUI/color topic enable for dialogue topic colouring. */
    public boolean colorTopicEnabled() {
        return getBool("color topic enable", "GUI");
    }
}
