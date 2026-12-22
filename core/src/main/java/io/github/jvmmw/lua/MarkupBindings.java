package io.github.jvmmw.lua;

import io.github.sosgames.engine.lua.LuaBindings;
import io.github.sosgames.engine.lua.LuaHost;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code openmw.markup} package: OpenMW
 * {@code apps/openmw/mwlua/markupbindings.cpp} @ f4bec41
 * ({@code loadYaml} from the VFS, {@code decodeYaml} from a string).
 *
 * <p>DIFFERS: the decoder is a small subset (block maps, block lists,
 * plain/quoted scalars, comments) rather than the full YAML parser
 * upstream uses. Anchors, flow collections beyond simple scalars, and
 * multi-line strings are unsupported.</p>
 */
public final class MarkupBindings implements LuaBindingPackage {

    public static final String MODULE = "openmw.markup";

    /** YAML source by VFS path; null when absent. */
    public interface Callbacks {
        default String readFile(String path) { return null; }
    }

    private final Callbacks callbacks;

    public MarkupBindings() {
        this(new Callbacks() { });
    }

    public MarkupBindings(Callbacks callbacks) {
        this.callbacks = callbacks != null ? callbacks : new Callbacks() { };
    }

    @Override
    public void register(LuaHost host) {
        host.addModule(MODULE, bindings -> install(bindings, callbacks));
    }

    // markupbindings.cpp:15-40 initMarkupPackage @ f4bec41.
    public static void install(LuaBindings api, Callbacks cb) {
        Callbacks callbacks = cb != null ? cb : new Callbacks() { };
        api.function("loadYaml", args -> {
            String path = args.string(1);
            String text = callbacks.readFile(path);
            if (text == null) {
                throw new IllegalArgumentException("File not found: " + path);
            }
            return decodeYaml(text);
        });
        api.function("decodeYaml", args -> decodeYaml(args.string(1)));
    }

    /** Decode the supported YAML subset into plain Lua data. */
    public static Object decodeYaml(String text) {
        List<String> lines = new ArrayList<>();
        for (String raw : text.split("\n", -1)) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            int comment = line.indexOf(" #");
            if (comment >= 0 && !line.trim().startsWith("#")) {
                line = line.substring(0, comment);
            }
            if (!line.trim().isEmpty() && !line.trim().startsWith("#")) {
                lines.add(line);
            }
        }
        if (lines.isEmpty()) {
            return null;
        }
        int[] pos = {0};
        return parseBlock(lines, pos, indentOf(lines.get(0)));
    }

    private static int indentOf(String line) {
        int indent = 0;
        while (indent < line.length() && line.charAt(indent) == ' ') {
            indent++;
        }
        return indent;
    }

    private static Object parseBlock(List<String> lines, int[] pos, int indent) {
        if (pos[0] >= lines.size()) {
            return null;
        }
        String first = lines.get(pos[0]).trim();
        if (first.startsWith("- ") || first.equals("-")) {
            List<Object> list = new ArrayList<>();
            while (pos[0] < lines.size()) {
                String line = lines.get(pos[0]);
                if (indentOf(line) != indent || !line.trim().startsWith("-")) {
                    break;
                }
                String item = line.trim().substring(1).trim();
                pos[0]++;
                if (item.isEmpty()) {
                    if (pos[0] < lines.size() && indentOf(lines.get(pos[0])) > indent) {
                        list.add(parseBlock(lines, pos, indentOf(lines.get(pos[0]))));
                    } else {
                        list.add(null);
                    }
                } else if (item.contains(": ") || item.endsWith(":")) {
                    // Inline first key of a map item: rewind by treating this line as a map entry.
                    Map<String, Object> map = new LinkedHashMap<>();
                    putEntry(map, item, lines, pos, indent + 2);
                    while (pos[0] < lines.size() && indentOf(lines.get(pos[0])) == indent + 2
                            && !lines.get(pos[0]).trim().startsWith("-")) {
                        String next = lines.get(pos[0]).trim();
                        pos[0]++;
                        putEntry(map, next, lines, pos, indent + 2);
                    }
                    list.add(map);
                } else {
                    list.add(scalar(item));
                }
            }
            return list;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        while (pos[0] < lines.size()) {
            String line = lines.get(pos[0]);
            if (indentOf(line) != indent || line.trim().startsWith("-")) {
                break;
            }
            String entry = line.trim();
            pos[0]++;
            putEntry(map, entry, lines, pos, indent);
        }
        return map;
    }

    private static void putEntry(Map<String, Object> map, String entry, List<String> lines, int[] pos, int indent) {
        int colon = entry.indexOf(':');
        if (colon < 0) {
            map.put(entry, scalar(entry));
            return;
        }
        String key = unquote(entry.substring(0, colon).trim());
        String rest = entry.substring(colon + 1).trim();
        if (!rest.isEmpty()) {
            map.put(key, scalar(rest));
        } else if (pos[0] < lines.size() && indentOf(lines.get(pos[0])) > indent) {
            map.put(key, parseBlock(lines, pos, indentOf(lines.get(pos[0]))));
        } else if (pos[0] < lines.size() && indentOf(lines.get(pos[0])) == indent
                && lines.get(pos[0]).trim().startsWith("-")) {
            map.put(key, parseBlock(lines, pos, indent));
        } else {
            map.put(key, null);
        }
    }

    private static Object scalar(String text) {
        String value = text.trim();
        if (value.equals("null") || value.equals("~")) {
            return null;
        }
        if (value.equals("true")) {
            return true;
        }
        if (value.equals("false")) {
            return false;
        }
        if ((value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2)
                || (value.startsWith("'") && value.endsWith("'") && value.length() >= 2)) {
            return unquote(value);
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException notLong) {
            // fall through to double
        }
        try {
            double number = Double.parseDouble(value);
            if (Double.isFinite(number)) {
                return number;
            }
        } catch (NumberFormatException notNumber) {
            // fall through to string
        }
        return value;
    }

    private static String unquote(String text) {
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            return text.substring(1, text.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        }
        if (text.length() >= 2 && text.startsWith("'") && text.endsWith("'")) {
            return text.substring(1, text.length() - 1).replace("''", "'");
        }
        return text;
    }
}
