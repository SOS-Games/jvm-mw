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
 *
 * <p>A GMST {@code DELE} subrecord erases the setting from the
 * accumulated map (later non-DELE records re-add it), mirroring
 * {@code EsmFile.readGmst}. Note upstream {@code GameSetting::load}
 * hardcodes {@code isDeleted=false} (loadgmst.cpp:8-15 @ f4bec41),
 * so the generic {@code eraseStatic} path (esmstore.cpp:450-455
 * @ f4bec41) never fires for GMST upstream; the local erase follows
 * the single-file reader, not upstream. A corrupt size or
 * truncated record/body/EOF stops that file's walk fail-open
 * (partial merge stands, as with missing names above, instead of
 * failing the load) and is counted in {@link Result#partialFiles()}.
 */
public final class PluginGmsts {

    /**
     * Files walked, settings written (puts), wall time of the merge,
     * DELE records applied (the named setting erased, whether or
     * not it was present), and files whose walk stopped early on
     * corrupt or truncated data (or failed with an IO error); a
     * partial file's earlier settings stand.
     */
    public record Result(int files, int settings, long millis, int deleted, int partialFiles) {
    }

    /** Per-file walk counters: puts, DELE erases, early (corrupt/truncated) stop. */
    static final class WalkStats {
        int merged;
        int deleted;
        boolean partial;
    }

    private enum GmstOutcome {
        PUT, DELETED, NONE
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
            return new Result(0, 0, 0, 0, 0);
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
            return new Result(0, 0, elapsedMs(start), 0, 0);
        }
        Path skip = skipFile == null ? null : skipFile.toAbsolutePath().normalize();
        int files = 0;
        int settings = 0;
        int deleted = 0;
        int partialFiles = 0;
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
                WalkStats stats = new WalkStats();
                walkGmsts(in, gmsts, stats);
                settings += stats.merged;
                deleted += stats.deleted;
                if (stats.partial) {
                    partialFiles++;
                }
                files++;
            } catch (IOException e) {
                // Partial merge stands; later plugins still apply.
                partialFiles++;
            }
        }
        return new Result(files, settings, elapsedMs(start), deleted, partialFiles);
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
     * (later records win; a DELE record erases). Returns the number
     * of settings put. A corrupt size or truncated record/body/EOF
     * stops the walk fail-open; use {@link #walkGmsts} where the
     * DELE count or the early stop matters.
     */
    static int collectGmsts(InputStream in, Map<String, Object> into) throws IOException {
        WalkStats stats = new WalkStats();
        walkGmsts(in, into, stats);
        return stats.merged;
    }

    /**
     * As {@link #collectGmsts} but accumulates per-file walk counters
     * into stats: puts, DELE erases, and {@code partial} set when the
     * walk stopped early (short header at EOF, corrupt record size,
     * truncated GMST body, or EOF while skipping a record body).
     * A clean EOF at a record boundary leaves {@code partial} clear.
     * Settings merged before the stop stay in into.
     */
    static void walkGmsts(InputStream in, Map<String, Object> into, WalkStats stats) throws IOException {
        byte[] header = new byte[16];
        while (true) {
            int headerBytes = readFully(in, header);
            if (headerBytes < 16) {
                if (headerBytes > 0) {
                    stats.partial = true;
                }
                return;
            }
            int size = leInt(header, 4);
            if (size < 0 || size > 64 * 1024 * 1024) {
                stats.partial = true;
                return;
            }
            if (header[0] == 'G' && header[1] == 'M' && header[2] == 'S' && header[3] == 'T') {
                if (size > 1024 * 1024) {
                    if (!skipFully(in, size)) {
                        stats.partial = true;
                        return;
                    }
                } else {
                    byte[] body = in.readNBytes(size);
                    if (body.length < size) {
                        stats.partial = true;
                        return;
                    }
                    GmstOutcome outcome = parseGmstBody(body, into);
                    if (outcome == GmstOutcome.PUT) {
                        stats.merged++;
                    } else if (outcome == GmstOutcome.DELETED) {
                        stats.deleted++;
                    }
                }
            } else if (!skipFully(in, size)) {
                stats.partial = true;
                return;
            }
        }
    }

    // Mirrors EsmFile.readGmst: scan the whole body first, then a
    // DELE erases the named setting even if a value subrecord is
    // also present; otherwise a seen value puts.
    private static GmstOutcome parseGmstBody(byte[] body, Map<String, Object> into) {
        String name = null;
        Object value = null;
        boolean deleted = false;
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
            boolean isDel = body[pos] == 'D' && body[pos + 1] == 'E' && body[pos + 2] == 'L' && body[pos + 3] == 'E';
            if (isName) {
                name = stripNul(body, pos + 8, subSize);
            } else if (isDel) {
                deleted = true;
            } else if (isFlt && subSize >= 4) {
                value = Float.intBitsToFloat(leInt(body, pos + 8));
            } else if (isInt && subSize >= 4) {
                value = leInt(body, pos + 8);
            } else if (isStr) {
                value = stripNul(body, pos + 8, subSize);
            }
            pos += 8 + subSize;
        }
        if (name != null && !name.isEmpty()) {
            String key = name.toLowerCase(Locale.ROOT);
            if (deleted) {
                into.remove(key);
                return GmstOutcome.DELETED;
            }
            if (value != null) {
                into.put(key, value);
                return GmstOutcome.PUT;
            }
        }
        return GmstOutcome.NONE;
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

    /** Skips count bytes; false when EOF hits first (truncated body). */
    private static boolean skipFully(InputStream in, long count) throws IOException {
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
                return false;
            }
            remaining -= read;
        }
        return true;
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
