package io.github.jvmmw.save;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Batch AW W3: pure save-to-local content-file remapping for
 * {@code GSCR} targeted-script refs.
 *
 * <p>Upstream shape (@ f4bec41): the script id itself is a RefId
 * string ({@code globalscript.cpp:13}), but a targeted script also
 * carries a wide {@code FRMR} FormId target ref
 * ({@code globalscript.cpp:21-24}; index + content file,
 * {@code formid.hpp:18}) beside the optional {@code TARG} string.
 * On load, {@code statemanagerimp.cpp:468-470} builds an index map
 * from the save's game files to the current content files
 * ({@code buildContentFileIndexMap}, {@code statemanagerimp.cpp:80-99}:
 * first case-insensitive name match per save index), installs it on
 * the reader, and {@link GlobalScript} load applies it
 * ({@code globalscript.cpp:25-29} + {@code esmreader.cpp:90-100}):
 * only refs with a content file are remapped, and a miss clears both
 * the target id and the target ref while the script row survives.
 *
 * <p>This port's converter historically kept the raw save
 * index/content ({@code OmwSaveConverter.readGlobalScript}), and the
 * app sink feeds those straight into local refnums, so a save made
 * under a different plugin load order resolved the wrong target.
 * The rules here mirror upstream: {@link #buildIndexMap} is the
 * {@code buildContentFileIndexMap} twin (comparing file names, so
 * local entries may be paths), and {@link #remapGlobals} applies it
 * to {@link ScriptStateSection.SavedGlobal} rows fail-open. A null
 * or empty current list means no local load order was supplied:
 * the rows pass through unchanged ({@code gatedOff}), which is the
 * converter's byte-identical default.
 */
public final class GscrRemapRules {

    private GscrRemapRules() {
    }

    /** Outcome of {@link #remapGlobals}: rows plus hit/miss counts. */
    public record RemapResult(List<ScriptStateSection.SavedGlobal> globals,
                              int remapped, int unmapped, boolean gatedOff) {
        public RemapResult {
            globals = globals == null ? List.of() : List.copyOf(globals);
        }
    }

    /**
     * Save index -&gt; current index for every save content file that
     * has a case-insensitive file-name match locally, first match
     * winning ({@code statemanagerimp.cpp:80-99 @ f4bec41}). Entries
     * with no usable file name never match.
     */
    public static Map<Integer, Integer> buildIndexMap(
            List<String> saveContentFiles, List<String> currentContentFiles) {
        Map<Integer, Integer> map = new LinkedHashMap<>();
        if (saveContentFiles == null || currentContentFiles == null) {
            return map;
        }
        List<String> currentNames = new ArrayList<>(currentContentFiles.size());
        for (String current : currentContentFiles) {
            currentNames.add(fileNameOf(current));
        }
        for (int iPrev = 0; iPrev < saveContentFiles.size(); iPrev++) {
            String prevName = fileNameOf(saveContentFiles.get(iPrev));
            if (prevName.isEmpty()) {
                continue;
            }
            for (int iCurrent = 0; iCurrent < currentNames.size(); iCurrent++) {
                if (prevName.equalsIgnoreCase(currentNames.get(iCurrent))) {
                    map.put(iPrev, iCurrent);
                    break;
                }
            }
        }
        return map;
    }

    /**
     * Remaps every {@code FRMR} target content file through
     * {@link #buildIndexMap}. Refs with no content file (negative,
     * e.g. generated) pass through untouched, as upstream's
     * {@code hasContentFile} gate does
     * ({@code esmreader.cpp:92 @ f4bec41}). A miss clears the target
     * id and zeroes the ref ({@code globalscript.cpp:27-28}) but
     * keeps the script row, counted in {@code unmapped}. A null or
     * empty {@code currentContentFiles} gates the whole remap off:
     * rows unchanged, both counts zero, {@code gatedOff} set.
     */
    public static RemapResult remapGlobals(
            List<ScriptStateSection.SavedGlobal> globals,
            List<String> saveContentFiles, List<String> currentContentFiles) {
        List<ScriptStateSection.SavedGlobal> rows =
            globals == null ? List.of() : globals;
        if (currentContentFiles == null || currentContentFiles.isEmpty()) {
            return new RemapResult(rows, 0, 0, true);
        }
        Map<Integer, Integer> map = buildIndexMap(saveContentFiles, currentContentFiles);
        List<ScriptStateSection.SavedGlobal> out = new ArrayList<>(rows.size());
        int remapped = 0;
        int unmapped = 0;
        for (ScriptStateSection.SavedGlobal row : rows) {
            int contentFile = row.targetRefContentFile();
            if (contentFile < 0) {
                out.add(row);
                continue;
            }
            Integer local = map.get(contentFile);
            if (local != null) {
                out.add(new ScriptStateSection.SavedGlobal(row.id(), row.running(),
                    row.targetId(), row.targetRefIndex(), local, row.variables()));
                remapped++;
            } else {
                out.add(new ScriptStateSection.SavedGlobal(row.id(), row.running(),
                    "", 0, -1, row.variables()));
                unmapped++;
            }
        }
        return new RemapResult(out, remapped, unmapped, false);
    }

    /** File-name part of a content entry (either separator), lowercased. */
    static String fileNameOf(String entry) {
        if (entry == null) {
            return "";
        }
        int cut = Math.max(entry.lastIndexOf('/'), entry.lastIndexOf('\\'));
        return (cut >= 0 ? entry.substring(cut + 1) : entry)
            .trim().toLowerCase(Locale.ROOT);
    }
}
