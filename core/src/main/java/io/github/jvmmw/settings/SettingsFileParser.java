package io.github.jvmmw.settings;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * INI settings file IO. Loading ports
 * {@code loadSettingsFile} ({@code components/settings/parser.cpp:14-84}
 * @ f4bec41): {@code #} comments, {@code [Category]} headers,
 * trimmed names/values, duplicate entries fail with a
 * line-numbered error ({@code fail}, {@code parser.cpp:355-360}).
 * The base64 {@code defaults.bin} mode is omitted (Java defaults
 * come from {@link SettingsCatalog}). Inline trailing comments
 * are part of the value, as upstream.
 *
 * <p>Saving is a canonical rewrite (deviation from upstream's
 * comment/order-preserving writer, {@code parser.cpp:86-344},
 * disclosed): categories sorted, entries in catalog order then
 * unknown keys sorted, user values only (defaults never written),
 * written only when content changed. No header comment is emitted.
 * Errors throw {@link IllegalStateException} with upstream
 * {@code fail} message text ({@code Error on line N in <file>:}).
 */
public final class SettingsFileParser {
    private SettingsFileParser() {
    }

    /** Parses a file into a fresh map (insert order preserved). */
    public static Map<SettingsStore.SettingKey, String> loadSettingsFile(Path file) throws IOException {
        Map<SettingsStore.SettingKey, String> settings = new LinkedHashMap<>();
        loadSettingsFile(file, settings, false);
        return settings;
    }

    // OpenMW parser.cpp:14-84 @ f4bec41 (non-base64 path).
    public static void loadSettingsFile(Path file, Map<SettingsStore.SettingKey, String> settings,
                                        boolean overrideExisting) throws IOException {
        String currentCategory = "";
        int lineNumber = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                ++lineNumber;
                int i = 0;
                if (!skipWhiteSpace(line, i)) {
                    continue;
                }
                i = skipPastWhiteSpace(line, i);
                if (line.charAt(i) == '#') {
                    continue;
                }
                if (line.charAt(i) == '[') {
                    int end = line.indexOf(']', i);
                    if (end < 0) {
                        fail(file, lineNumber, "unterminated category");
                    }
                    currentCategory = trim(line.substring(i + 1, end));
                    i = end + 1;
                }
                if (!skipWhiteSpace(line, i)) {
                    continue;
                }
                i = skipPastWhiteSpace(line, i);
                if (currentCategory.isEmpty()) {
                    fail(file, lineNumber, "empty category name");
                }
                int settingEnd = line.indexOf('=', i);
                if (settingEnd < 0) {
                    fail(file, lineNumber, "unterminated setting name");
                }
                String setting = trim(line.substring(i, settingEnd));
                String value = trim(line.substring(settingEnd + 1));
                SettingsStore.SettingKey key = new SettingsStore.SettingKey(currentCategory, setting);
                if (overrideExisting) {
                    settings.put(key, value);
                } else if (settings.containsKey(key)) {
                    fail(file, lineNumber, "duplicate setting: [" + currentCategory + "] " + setting);
                } else {
                    settings.put(key, value);
                }
            }
        }
    }

    /**
     * Tolerant layered load for openmw.cfg-shaped files: sectioned
     * entries only (top-level data/content lines are skipped, unlike
     * the strict settings.cfg parse), later entries override earlier
     * layers in the target map. Returns entries written.
     */
    public static int loadLayeredCfg(Path file, Map<SettingsStore.SettingKey, String> settings)
            throws IOException {
        String currentCategory = "";
        int loaded = 0;
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                int i = 0;
                if (!skipWhiteSpace(line, i)) {
                    continue;
                }
                i = skipPastWhiteSpace(line, i);
                if (line.charAt(i) == '#') {
                    continue;
                }
                if (line.charAt(i) == '[') {
                    int end = line.indexOf(']', i);
                    if (end < 0) {
                        continue;
                    }
                    currentCategory = trim(line.substring(i + 1, end));
                    i = end + 1;
                }
                if (currentCategory.isEmpty() || !skipWhiteSpace(line, i)) {
                    continue;
                }
                i = skipPastWhiteSpace(line, i);
                int settingEnd = line.indexOf('=', i);
                if (settingEnd < 0) {
                    continue;
                }
                String setting = trim(line.substring(i, settingEnd));
                if (setting.isEmpty()) {
                    continue;
                }
                String value = trim(line.substring(settingEnd + 1));
                settings.put(new SettingsStore.SettingKey(currentCategory, setting), value);
                loaded++;
            }
        }
        return loaded;
    }

    /**
     * Canonical save in catalog order for one catalog; returns
     * true when the file was (re)written. Categories sorted;
     * within a category, catalog order first, unknown keys after,
     * sorted by name; unknown categories preserved.
     */
    public static boolean saveSettingsFile(Path file, Map<SettingsStore.SettingKey, String> settings,
                                           SettingsCatalog catalog) throws IOException {
        String content = renderCanonical(settings, catalog);
        return writeIfChanged(file, content);
    }

    /** Canonical save without catalog order (all keys sorted). */
    public static boolean saveSettingsFile(Path file, Map<SettingsStore.SettingKey, String> settings)
            throws IOException {
        return saveSettingsFile(file, settings, new SettingsCatalog(List.of()));
    }

    private static String renderCanonical(Map<SettingsStore.SettingKey, String> settings,
                                          SettingsCatalog catalog) {
        Map<String, List<SettingsStore.SettingKey>> byCategory = new TreeMap<>();
        for (SettingsStore.SettingKey key : settings.keySet()) {
            byCategory.computeIfAbsent(key.category(), c -> new ArrayList<>()).add(key);
        }
        Map<SettingsStore.SettingKey, Integer> catalogOrder = new LinkedHashMap<>();
        if (catalog != null) {
            int index = 0;
            for (SettingsCatalog.Entry entry : catalog.entries()) {
                catalogOrder.put(entry.key(), index++);
            }
        }
        StringBuilder out = new StringBuilder();
        boolean firstCategory = true;
        for (Map.Entry<String, List<SettingsStore.SettingKey>> category : byCategory.entrySet()) {
            List<SettingsStore.SettingKey> keys = category.getValue();
            keys.sort((a, b) -> {
                Integer oa = catalogOrder.get(a);
                Integer ob = catalogOrder.get(b);
                if (oa != null && ob != null) {
                    return Integer.compare(oa, ob);
                }
                if (oa != null) {
                    return -1;
                }
                if (ob != null) {
                    return 1;
                }
                return a.setting().compareTo(b.setting());
            });
            if (!firstCategory) {
                out.append('\n');
            }
            firstCategory = false;
            out.append('[').append(category.getKey()).append(']').append('\n');
            for (SettingsStore.SettingKey key : keys) {
                out.append(key.setting()).append(" = ").append(settings.get(key)).append('\n');
            }
        }
        return out.toString();
    }

    // Write-only-if-changed, mirroring parser.cpp:336-343 @ f4bec41.
    private static boolean writeIfChanged(Path file, String content) throws IOException {
        if (Files.exists(file)) {
            String existing = Files.readString(file, StandardCharsets.UTF_8);
            if (existing.equals(content)) {
                return false;
            }
        }
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return true;
    }

    // OpenMW parser.cpp:355-360 @ f4bec41 (fail): line-numbered.
    private static void fail(Path file, int line, String message) {
        throw new IllegalStateException("Error on line " + line + " in " + file + ":\n" + message);
    }

    // OpenMW parser.cpp:346-353 @ f4bec41 (skipWhiteSpace): classic
    // locale spaces only (space, tab, LF, VT, FF, CR).
    public static boolean skipWhiteSpace(String line, int i) {
        return skipPastWhiteSpace(line, i) < line.length();
    }

    static int skipPastWhiteSpace(String line, int i) {
        int index = i;
        while (index < line.length() && isSpace(line.charAt(index))) {
            ++index;
        }
        return index;
    }

    static boolean isSpace(char c) {
        return c == ' ' || (c >= '\t' && c <= '\r');
    }

    /** Trims classic-locale whitespace from both ends. */
    public static String trim(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }
}
