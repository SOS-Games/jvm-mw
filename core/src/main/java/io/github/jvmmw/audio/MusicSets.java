package io.github.jvmmw.audio;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure region-to-track mapping. No files, no playback: hand it a list of
 * VFS paths (see {@link AudioFileLister}) and a region name, get back the
 * music set or ambient loop for that region. Every method here is tested
 * with a fake file list.
 *
 * <p>Vanilla Morrowind data has one shared explore folder
 * ({@code music/explore/}) and no per-region music folders, so every region
 * falls back to that set. A mod that adds {@code music/<region-slug>/} gets
 * its own set automatically. Title tracks never join the explore rotation.
 *
 * <p>Ambient loops in vanilla data are short wind, water and swamp wav
 * files under {@code sound/fx/envrn/} and {@code sound/fx/regn/}. Regions
 * pick from a small preference table of real file names; the first file
 * that exists in the list wins, ending at a generic light wind.
 */
public final class MusicSets {

    public static final String EXPLORE_FOLDER = "explore";

    private static final String[] MUSIC_EXTENSIONS = {".mp3", ".ogg", ".wav"};

    /** Candidate ambient files per region keyword, checked in order. */
    private static final String[][] AMBIENT_BY_KEYWORD = {
        {"bitter", "sound/fx/envrn/swamp01.wav", "sound/fx/envrn/swamp02.wav", "sound/fx/envrn/swamp03.wav"},
        {"ashland", "sound/fx/regn/wnddes.wav", "sound/fx/envrn/wind_hvy.wav"},
        {"red mountain", "sound/fx/regn/wnddes.wav", "sound/fx/envrn/wind_hvy.wav"},
        {"dagoth", "sound/fx/regn/wnddes.wav", "sound/fx/envrn/wind_hvy.wav"},
        {"grazeland", "sound/fx/regn/wndtree.wav", "sound/fx/envrn/wind_lt.wav"},
        {"west gash", "sound/fx/regn/wndlow.wav", "sound/fx/envrn/wind_lt.wav"},
        {"sheogorad", "sound/fx/regn/wndcalm.wav", "sound/fx/envrn/wind_lt.wav"},
        {"azura", "sound/fx/envrn/watr_wave.wav", "sound/fx/envrn/wind_lt.wav"},
        {"ascadian", "sound/fx/envrn/wind_lt.wav"},
        {"molag", "sound/fx/regn/wndlow.wav", "sound/fx/envrn/wind_lt.wav"},
    };

    private static final String[] AMBIENT_FALLBACK = {
        "sound/fx/envrn/wind_lt.wav",
        "sound/fx/regn/wndcalm.wav",
        "sound/fx/envrn/wind_hvy.wav",
    };

    public static final String AMBIENT_UNDERWATER = "sound/fx/envrn/undrwatr.wav";

    private MusicSets() {
    }

    /**
     * Lowercase VFS form of a path: forward slashes, no leading slash.
     * Accepts already-normalized paths unchanged.
     */
    public static String normalize(String vfsPath) {
        if (vfsPath == null) {
            return "";
        }
        String p = vfsPath.replace('\\', '/').toLowerCase(Locale.ROOT);
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        return p;
    }

    /** Normalized set of paths, for repeated membership checks. */
    public static Set<String> normalizeAll(List<String> paths) {
        Set<String> out = new LinkedHashSet<>();
        if (paths != null) {
            for (String p : paths) {
                String n = normalize(p);
                if (!n.isEmpty()) {
                    out.add(n);
                }
            }
        }
        return out;
    }

    /** Sorted music files directly inside {@code music/<folder>/}. */
    public static List<String> tracksInFolder(Set<String> normalizedPaths, String folder) {
        List<String> out = new ArrayList<>();
        String prefix = "music/" + normalize(folder) + "/";
        for (String p : normalizedPaths) {
            if (p.startsWith(prefix) && isMusicFile(p)) {
                String rest = p.substring(prefix.length());
                if (!rest.contains("/") && !rest.contains("title")) {
                    out.add(p);
                }
            }
        }
        out.sort(null);
        return out;
    }

    /**
     * The music set for a region: the region's own folder when the data has
     * one ({@code music/bitter-coast/} for "Bitter Coast", underscore and
     * squashed spellings also tried), else the shared explore set, else any
     * music outside the battle and special folders. Empty when nothing is
     * found, which the caller treats as silence.
     */
    public static List<String> musicSetForRegion(String regionName, Set<String> normalizedPaths) {
        for (String slug : regionSlugs(regionName)) {
            List<String> own = tracksInFolder(normalizedPaths, slug);
            if (!own.isEmpty()) {
                return own;
            }
        }
        List<String> explore = tracksInFolder(normalizedPaths, EXPLORE_FOLDER);
        if (!explore.isEmpty()) {
            return explore;
        }
        return allExploreTracks(normalizedPaths);
    }

    /** Folder name identifying a set, for change detection. The explore fallback shares one key. */
    public static String setKeyForRegion(String regionName, Set<String> normalizedPaths) {
        for (String slug : regionSlugs(regionName)) {
            if (!tracksInFolder(normalizedPaths, slug).isEmpty()) {
                return "music/" + slug;
            }
        }
        return "music/" + EXPLORE_FOLDER;
    }

    /**
     * The ambient loop for a region, or {@code null} when no candidate file
     * exists. Underwater always prefers the muffled underwater loop.
     */
    public static String ambientForRegion(String regionName, boolean underwater,
        Set<String> normalizedPaths) {
        if (underwater && normalizedPaths.contains(AMBIENT_UNDERWATER)) {
            return AMBIENT_UNDERWATER;
        }
        String region = regionName == null ? "" : regionName.toLowerCase(Locale.ROOT);
        for (String[] row : AMBIENT_BY_KEYWORD) {
            if (region.contains(row[0])) {
                String hit = firstPresent(normalizedPaths, row, 1);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return firstPresent(normalizedPaths, AMBIENT_FALLBACK, 0);
    }

    /** Display name for the F3 dump: base file name, or {@code -} when there is none. */
    public static String displayName(String vfsPath) {
        if (vfsPath == null || vfsPath.isEmpty()) {
            return "-";
        }
        int slash = vfsPath.lastIndexOf('/');
        return slash >= 0 ? vfsPath.substring(slash + 1) : vfsPath;
    }

    private static List<String> allExploreTracks(Set<String> normalizedPaths) {
        List<String> out = new ArrayList<>();
        for (String p : normalizedPaths) {
            if (p.startsWith("music/") && isMusicFile(p) && !p.contains("title")
                && !p.startsWith("music/battle/") && !p.startsWith("music/special/")) {
                out.add(p);
            }
        }
        out.sort(null);
        return out;
    }

    private static boolean isMusicFile(String path) {
        for (String ext : MUSIC_EXTENSIONS) {
            if (path.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private static String firstPresent(Set<String> paths, String[] candidates, int from) {
        for (int i = from; i < candidates.length; i++) {
            if (paths.contains(candidates[i])) {
                return candidates[i];
            }
        }
        return null;
    }

    /** "Bitter Coast" gives [bitter-coast, bitter_coast, bittercoast]. */
    static List<String> regionSlugs(String regionName) {
        List<String> out = new ArrayList<>(3);
        if (regionName == null || regionName.isBlank()) {
            return out;
        }
        String lower = regionName.toLowerCase(Locale.ROOT).trim();
        StringBuilder dashed = new StringBuilder();
        StringBuilder squashed = new StringBuilder();
        boolean lastDash = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                dashed.append(c);
                squashed.append(c);
                lastDash = false;
            } else if (dashed.length() > 0 && !lastDash) {
                dashed.append('-');
                lastDash = true;
            }
        }
        String hyphen = dashed.toString().replaceAll("-+$", "");
        String under = hyphen.replace('-', '_');
        String flat = squashed.toString();
        out.add(hyphen);
        if (!under.equals(hyphen)) {
            out.add(under);
        }
        if (!flat.equals(hyphen) && !flat.equals(under)) {
            out.add(flat);
        }
        return out;
    }
}
