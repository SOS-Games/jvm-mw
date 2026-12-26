package io.github.jvmmw.esm;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GMST overrides from the OpenMW content list, merged in content
 * order so later plugins win, exactly as the store layers them for
 * {@code core.gmst} readers (loadgmst.cpp:8-15 @ f4bec41 shape: Float
 * for FLTV, Integer for INTV, String for STRV, lowercase keys).
 * Upstream loads every content file through one loader in list
 * order (worldimp.cpp:2769-2798 {@code loadContentFiles} @ f4bec41,
 * registering .esm/.esp/.omwgame/.omwaddon/.project at :2775-2779;
 * esmloader.cpp:31-58 stores each file in turn), so GMSTs merge
 * with everything else, later-wins. Only GMST records are read;
 * plugin records proper stay single-ESM for now. The base file
 * already in the map is skipped by path.
 *
 * <p>Two entry points share one merge: the cfg-based
 * {@link #applyOverrides(Map, Path, List, Path)} (cfg {@code content=}
 * order) and {@link #applyOverrides(Map, List, List, Path)} taking
 * an explicit ordered name list — the saved load order persisted
 * by the load-order screen — plus the data dirs names resolve
 * against. One deliberate divergence from upstream (which throws
 * on a missing content file, worldimp.cpp:2792-2796): names that
 * resolve to no regular file in any data dir are skipped, and
 * missing data dirs are tolerated, so a stale saved order never
 * breaks boot.
 */
public final class PluginGmsts {

    /** Files walked, settings written (puts), wall time of the merge. */
    public record Result(int files, int settings, long millis) {
    }

    private PluginGmsts() {
    }

    /** Standard user cfg locations (Documents/My Games on Windows). */
    public static Path defaultCfg() {
        String configured = System.getenv("JVMMW_OPENMW_CFG");
        if (configured == null || configured.isBlank()) {
            configured = System.getProperty("jvmmw.openmwCfg");
        }
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured.trim());
        }
        Path home = Path.of(System.getProperty("user.home", "."));
        Path docs = home.resolve("Documents").resolve("My Games").resolve("OpenMW").resolve("openmw.cfg");
        if (Files.isRegularFile(docs)) {
            return docs;
        }
        Path linux = home.resolve(".config").resolve("openmw").resolve("openmw.cfg");
        return Files.isRegularFile(linux) ? linux : docs;
    }

    /**
     * Merge GMST overrides from cfgFile into gmsts. Content entries
     * resolve against cfg data dirs in order, then extraDataDirs.
     * skipFile (the base ESM already in the map) is not re-walked.
     * Missing cfg or unreadable plugins degrade to what was merged.
     * Kept source-compatible; delegates to the ordered-names merge
     * with the cfg {@code content=} order.
     */
    public static Result applyOverrides(Map<String, Object> gmsts, Path cfgFile,
                                        List<Path> extraDataDirs, Path skipFile) {
        long start = System.nanoTime();
        if (cfgFile == null || !Files.isRegularFile(cfgFile)) {
            return new Result(0, 0, 0);
        }
        CfgParse parsed = parseCfg(cfgFile);
        List<Path> dataDirs = new ArrayList<>(parsed.dataDirs());
        if (extraDataDirs != null) {
            for (Path dir : extraDataDirs) {
                if (dir != null && !dataDirs.contains(dir)) {
                    dataDirs.add(dir);
                }
            }
        }
        return mergeInOrder(start, gmsts, parsed.content(), dataDirs, skipFile);
    }

    /**
     * Merge GMSTs from contentNames into gmsts, later names winning,
     * resolving each name against dataDirs in order (first regular
     * file wins). This is the saved-load-order entry point: pass the
     * persisted {@code [Game] content=} names when the caller has
     * them. Only plugin files participate
     * ({@link PluginLoadOrder#isPluginFile}: .esm/.esp/.omwaddon/
     * .omwgame/.project); other names (.omwscripts, notes) are
     * ignored. Names that resolve to no file are skipped (see class
     * doc), missing data dirs are tolerated, and skipFile (the base
     * ESM already in the map) is not re-walked. Null/empty inputs
     * merge nothing.
     */
    public static Result applyOverrides(Map<String, Object> gmsts, List<String> contentNames,
                                        List<Path> dataDirs, Path skipFile) {
        return mergeInOrder(System.nanoTime(), gmsts, contentNames, dataDirs, skipFile);
    }

    private static Result mergeInOrder(long start, Map<String, Object> gmsts,
                                       List<String> contentNames, List<Path> dataDirs,
                                       Path skipFile) {
        if (gmsts == null || contentNames == null || contentNames.isEmpty()) {
            return new Result(0, 0, elapsedMs(start));
        }
        Path skip = skipFile == null ? null : skipFile.toAbsolutePath().normalize();
        int files = 0;
        int settings = 0;
        for (String name : contentNames) {
            if (name == null || name.isBlank() || !PluginLoadOrder.isPluginFile(name)) {
                continue;
            }
            Path resolved = null;
            if (dataDirs != null) {
                for (Path dir : dataDirs) {
                    if (dir == null) {
                        continue;
                    }
                    Path candidate = dir.resolve(name);
                    if (Files.isRegularFile(candidate)) {
                        resolved = candidate;
                        break;
                    }
                }
            }
            if (resolved == null) {
                // Unresolved name: skipped by design (class doc).
                continue;
            }
            if (skip != null && resolved.toAbsolutePath().normalize().equals(skip)) {
                continue;
            }
            try (InputStream in = new BufferedInputStream(Files.newInputStream(resolved), 65536)) {
                settings += collectGmsts(in, gmsts);
                files++;
            } catch (IOException e) {
                // Partial merge stands; later plugins still apply.
            }
        }
        return new Result(files, settings, elapsedMs(start));
    }

    /** Content file names from cfgFile in order (empty when absent). */
    public static List<String> contentList(Path cfgFile) {
        if (cfgFile == null || !Files.isRegularFile(cfgFile)) {
            return List.of();
        }
        return List.copyOf(parseCfg(cfgFile).content());
    }

    /** data= dirs from cfgFile in order (empty when absent). */
    public static List<Path> dataDirs(Path cfgFile) {
        if (cfgFile == null || !Files.isRegularFile(cfgFile)) {
            return List.of();
        }
        return List.copyOf(parseCfg(cfgFile).dataDirs());
    }

    private record CfgParse(List<Path> dataDirs, List<String> content) {
    }

    private static CfgParse parseCfg(Path cfgFile) {
        List<Path> dataDirs = new ArrayList<>();
        List<String> content = new ArrayList<>();
        try {
            String text = new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8);
            for (String line : text.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                int eq = trimmed.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String key = trimmed.substring(0, eq).trim();
                String value = unquote(trimmed.substring(eq + 1).trim());
                if (key.equalsIgnoreCase("data")) {
                    if (!value.isEmpty()) {
                        dataDirs.add(Path.of(value));
                    }
                } else if (key.equalsIgnoreCase("content")) {
                    if (!value.isEmpty()) {
                        content.add(value);
                    }
                }
            }
        } catch (IOException e) {
            // Partial parse stands.
        }
        return new CfgParse(dataDirs, content);
    }

    /**
     * Walks ESM records in order, merging each GMST record into into
     * (later records win). Stops quietly at a corrupt size or EOF.
     */
    static int collectGmsts(InputStream in, Map<String, Object> into) throws IOException {
        int merged = 0;
        byte[] header = new byte[16];
        while (true) {
            if (readFully(in, header) < 16) {
                return merged;
            }
            int size = leInt(header, 4);
            if (size < 0 || size > 64 * 1024 * 1024) {
                return merged;
            }
            if (header[0] == 'G' && header[1] == 'M' && header[2] == 'S' && header[3] == 'T') {
                if (size > 1024 * 1024) {
                    skipFully(in, size);
                } else {
                    byte[] body = in.readNBytes(size);
                    if (body.length < size) {
                        return merged;
                    }
                    if (parseGmstBody(body, into)) {
                        merged++;
                    }
                }
            } else {
                skipFully(in, size);
            }
        }
    }

    private static boolean parseGmstBody(byte[] body, Map<String, Object> into) {
        String name = null;
        Object value = null;
        int pos = 0;
        while (pos + 8 <= body.length) {
            int subSize = leInt(body, pos + 4);
            if (subSize < 0 || pos + 8 + subSize > body.length) {
                break;
            }
            boolean isName = body[pos] == 'N' && body[pos + 1] == 'A' && body[pos + 2] == 'M' && body[pos + 3] == 'E';
            boolean isFlt = body[pos] == 'F' && body[pos + 1] == 'L' && body[pos + 2] == 'T' && body[pos + 3] == 'V';
            boolean isInt = body[pos] == 'I' && body[pos + 1] == 'N' && body[pos + 2] == 'T' && body[pos + 3] == 'V';
            boolean isStr = body[pos] == 'S' && body[pos + 1] == 'T' && body[pos + 2] == 'R' && body[pos + 3] == 'V';
            if (isName) {
                name = stripNul(body, pos + 8, subSize);
            } else if (isFlt && subSize >= 4) {
                value = Float.intBitsToFloat(leInt(body, pos + 8));
            } else if (isInt && subSize >= 4) {
                value = leInt(body, pos + 8);
            } else if (isStr) {
                value = stripNul(body, pos + 8, subSize);
            }
            pos += 8 + subSize;
        }
        if (name != null && !name.isEmpty() && value != null) {
            into.put(name.toLowerCase(Locale.ROOT), value);
            return true;
        }
        return false;
    }

    private static int readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int read = in.read(buf, off, buf.length - off);
            if (read < 0) {
                break;
            }
            off += read;
        }
        return off;
    }

    private static void skipFully(InputStream in, long count) throws IOException {
        long remaining = count;
        byte[] scratch = new byte[8192];
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
                continue;
            }
            int read = in.read(scratch, 0, (int) Math.min(scratch.length, remaining));
            if (read < 0) {
                return;
            }
            remaining -= read;
        }
    }

    private static int leInt(byte[] bytes, int off) {
        return ByteBuffer.wrap(bytes, off, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
    }

    private static String stripNul(byte[] bytes, int off, int len) {
        int end = off;
        while (end < off + len && bytes[end] != 0) {
            end++;
        }
        return new String(bytes, off, end - off, StandardCharsets.UTF_8);
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
