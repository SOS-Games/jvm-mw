package io.github.jvmmw.lua;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parsed {@code .omwscripts} configuration: OpenMW
 * {@code components/lua/configuration.cpp:228-284} (parseOMWScripts) and
 * {@code :64-95} (init merge/dedup) @ f4bec41, over
 * {@code components/esm/luascripts.hpp:21-29} flags.
 *
 * <p>One line per script: {@code TAG,TAG: path/to/script.lua}. Tags are the
 * container flags GLOBAL/CUSTOM/PLAYER/MENU/LOAD plus the 17 record-type
 * tags. Text files never set MERGE, so a repeated path keeps the last
 * occurrence; a GLOBAL/non-GLOBAL mismatch for the same path throws, as in
 * upstream. Paths must end in {@code .lua} (case-insensitive).</p>
 *
 * <p>SKIPPED: ESM REC_LUAL records (omwgame/omwaddon content only;
 * Morrowind.esm carries none) and per-record/per-refnum entries, which only
 * ESM records can express. Text entries therefore carry flags and types.</p>
 */
public final class LuaScriptsConfig {

    /** Container flags (ESM::LuaScriptCfg::Flags, luascripts.hpp:21-27 @ f4bec41). */
    public enum Flag {
        GLOBAL, CUSTOM, PLAYER, MENU, LOAD
    }

    // components/lua/configuration.cpp:27-45 @ f4bec41 (typeTagsByName).
    private static final Set<String> TYPE_TAGS = Set.of(
            "ACTIVATOR", "ARMOR", "BOOK", "CLOTHING", "CONTAINER", "CREATURE", "DOOR",
            "INGREDIENT", "LIGHT", "MISC_ITEM", "NPC", "POTION", "WEAPON", "APPARATUS",
            "LOCKPICK", "PROBE", "REPAIR");

    /** One configured script. {@code path} is the normalized (lowercased) VFS path. */
    public record Entry(String path, Set<Flag> flags, Set<String> types) {
        public boolean isGlobal() {
            return flags.contains(Flag.GLOBAL);
        }

        public boolean isCustom() {
            return flags.contains(Flag.CUSTOM);
        }

        public boolean isPlayer() {
            return flags.contains(Flag.PLAYER);
        }

        public boolean isMenu() {
            return flags.contains(Flag.MENU);
        }

        public boolean isLoad() {
            return flags.contains(Flag.LOAD);
        }

        public boolean isLocal() {
            return isCustom() || !types.isEmpty();
        }
    }

    private final List<Entry> entries;

    private LuaScriptsConfig(List<Entry> entries) {
        this.entries = entries;
    }

    public List<Entry> entries() {
        return entries;
    }

    public static LuaScriptsConfig empty() {
        return new LuaScriptsConfig(List.of());
    }

    /** Normalize a script path the way upstream VFS paths compare (lowercase, forward slashes). */
    public static String normalize(String path) {
        if (path == null) {
            return "";
        }
        String normalized = path.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(normalized.length());
        boolean previousSlash = false;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '/') {
                if (previousSlash) {
                    continue;
                }
                previousSlash = true;
            } else {
                previousSlash = false;
            }
            out.append(c);
        }
        String result = out.toString();
        while (result.startsWith("/")) {
            result = result.substring(1);
        }
        while (result.startsWith("./")) {
            result = result.substring(2);
        }
        return result;
    }

    /**
     * Parse one {@code .omwscripts} text (configuration.cpp:228-284).
     *
     * @throws IllegalArgumentException on a missing colon, a non-.lua path,
     *                                  or an unknown tag (upstream throws runtime_error)
     */
    public static LuaScriptsConfig parse(String text) {
        List<Entry> raw = new ArrayList<>();
        if (text == null) {
            return new LuaScriptsConfig(List.of());
        }
        for (String rawLine : text.split("\n", -1)) {
            String line = rawLine;
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            line = stripSpaces(line, true, false);
            if (line.isEmpty() || line.charAt(0) == '#') {
                continue;
            }
            line = stripSpaces(line, false, true);
            if (!line.toLowerCase(Locale.ROOT).endsWith(".lua")) {
                throw new IllegalArgumentException(
                        "Lua script should have suffix '.lua', got: " + abbreviate(line));
            }
            int colon = line.indexOf(':');
            if (colon < 0) {
                throw new IllegalArgumentException("No flags found in: " + line);
            }
            String tagsStr = line.substring(0, colon);
            String scriptPath = stripSpaces(line.substring(colon + 1), true, false);
            Set<Flag> flags = EnumSet.noneOf(Flag.class);
            Set<String> types = new LinkedHashSet<>();
            int pos = 0;
            while (pos < tagsStr.length()) {
                while (pos < tagsStr.length()
                        && (isSpace(tagsStr.charAt(pos)) || tagsStr.charAt(pos) == ',')) {
                    pos++;
                }
                int start = pos;
                while (pos < tagsStr.length()
                        && !isSpace(tagsStr.charAt(pos)) && tagsStr.charAt(pos) != ',') {
                    pos++;
                }
                if (start == pos) {
                    break;
                }
                String tag = tagsStr.substring(start, pos);
                try {
                    flags.add(Flag.valueOf(tag));
                } catch (IllegalArgumentException notFlag) {
                    if (TYPE_TAGS.contains(tag)) {
                        types.add(tag);
                    } else {
                        throw new IllegalArgumentException("Unknown tag '" + tag + "' in: " + line);
                    }
                }
            }
            raw.add(new Entry(normalize(scriptPath), Set.copyOf(flags), Set.copyOf(types)));
        }
        return finish(raw);
    }

    /** Merge several texts in order (builtin first, then content files); later wins per path. */
    public static LuaScriptsConfig parseAll(List<String> texts) {
        List<Entry> raw = new ArrayList<>();
        if (texts != null) {
            for (String text : texts) {
                if (text != null) {
                    raw.addAll(parse(text).entries);
                }
            }
        }
        return finish(raw);
    }

    // configuration.cpp:64-95 @ f4bec41: last occurrence wins; GLOBAL
    // mismatch throws; GLOBAL with other flags or types throws.
    private static LuaScriptsConfig finish(List<Entry> raw) {
        Map<String, Entry> byPath = new LinkedHashMap<>();
        for (Entry entry : raw) {
            if (entry.isGlobal()) {
                if (entry.flags().size() != 1) {
                    throw new IllegalArgumentException(
                            "Global script can not have local flags: " + entry.path());
                }
                if (!entry.types().isEmpty()) {
                    throw new IllegalArgumentException(
                            "Global script can not have per-type and per-object configuration" + entry.path());
                }
            }
            Entry previous = byPath.get(entry.path());
            if (previous != null && previous.isGlobal() != entry.isGlobal()) {
                throw new IllegalArgumentException("Flags mismatch for " + entry.path());
            }
            // Last wins: remove first so the survivor keeps its own position.
            byPath.remove(entry.path());
            byPath.put(entry.path(), entry);
        }
        return new LuaScriptsConfig(List.copyOf(byPath.values()));
    }

    /** Autostart entries for one container flag, in config order. */
    public List<Entry> autostart(Flag flag) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.flags().contains(flag)) {
                out.add(entry);
            }
        }
        return out;
    }

    /** Local scripts an object receives from its record type (configuration.cpp getLocalConf). */
    public List<Entry> localForType(String typeTag) {
        if (typeTag == null) {
            return List.of();
        }
        String wanted = typeTag.toUpperCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        for (Entry entry : entries) {
            if (entry.types().contains(wanted)) {
                out.add(entry);
            }
        }
        return out;
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == '\f';
    }

    private static String stripSpaces(String text, boolean left, boolean right) {
        int start = 0;
        int end = text.length();
        if (left) {
            while (start < end && isSpace(text.charAt(start))) {
                start++;
            }
        }
        if (right) {
            while (end > start && isSpace(text.charAt(end - 1))) {
                end--;
            }
        }
        return text.substring(start, end);
    }

    private static String abbreviate(String line) {
        return line.length() <= 300 ? line : line.substring(0, 300);
    }
}
