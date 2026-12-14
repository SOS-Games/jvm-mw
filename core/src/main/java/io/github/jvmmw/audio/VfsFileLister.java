package io.github.jvmmw.audio;

import io.github.jvmmw.bsa.BsaArchive;
import io.github.jvmmw.resource.TestData;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Production {@link AudioFileLister}. {@link TestData} has no public listing
 * API, so this reads the same sources the VFS mounts, through their public
 * entry points: the file names inside {@code Morrowind.bsa} and a walk of
 * the loose {@code music/} and {@code sound/} folders under the data root
 * and any {@code jvmmw.data.extra} folders from {@code local.properties}.
 * Only {@code music/} and {@code sound/} paths are kept. Any failure is
 * silent and just yields fewer paths; the result is cached after one pass.
 */
public final class VfsFileLister implements AudioFileLister {

    private List<String> cached;

    @Override
    public synchronized List<String> listAudioPaths() {
        if (cached == null) {
            cached = discover();
        }
        return cached;
    }

    private static List<String> discover() {
        Set<String> found = new LinkedHashSet<>();
        Path data = null;
        try {
            data = TestData.dataRoot();
        } catch (RuntimeException ignored) {
            // No data root: fall through with whatever loose folders exist.
        }
        if (data != null) {
            try {
                Path bsa = data.resolve("Morrowind.bsa");
                if (Files.isRegularFile(bsa)) {
                    for (String p : new BsaArchive(bsa).paths()) {
                        addIfAudio(found, p);
                    }
                }
            } catch (Exception ignored) {
                // A bad BSA means no packed music; loose files may still exist.
            }
            walkLoose(found, data);
        }
        for (Path extra : extraDirs()) {
            walkLoose(found, extra);
        }
        return new ArrayList<>(found);
    }

    private static void walkLoose(Set<String> found, Path root) {
        for (String sub : new String[] {"music", "sound"}) {
            Path dir = root.resolve(sub);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.filter(Files::isRegularFile).forEach(file -> {
                    String rel = sub + "/" + dir.relativize(file).toString().replace('\\', '/');
                    addIfAudio(found, rel);
                });
            } catch (IOException | RuntimeException ignored) {
                // Unreadable folder: skip it, keep the rest.
            }
        }
    }

    private static void addIfAudio(Set<String> found, String path) {
        String n = MusicSets.normalize(path);
        if (n.startsWith("music/") || n.startsWith("sound/")) {
            found.add(n);
        }
    }

    /** Mirrors the {@code jvmmw.data.extra} reading in TestData, best effort only. */
    private static List<Path> extraDirs() {
        List<Path> dirs = new ArrayList<>();
        String raw = System.getenv("JVMMW_DATA_EXTRA");
        if (raw == null || raw.isBlank()) {
            raw = System.getProperty("jvmmw.data.extra");
        }
        if (raw == null || raw.isBlank()) {
            Path local = Path.of("local.properties");
            if (Files.isRegularFile(local)) {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(local)) {
                    p.load(in);
                    raw = p.getProperty("jvmmw.data.extra");
                } catch (IOException | RuntimeException ignored) {
                    raw = null;
                }
            }
        }
        if (raw == null) {
            return dirs;
        }
        for (String part : raw.split(";")) {
            String trimmed = part.trim();
            if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
                trimmed = trimmed.substring(1, trimmed.length() - 1);
            }
            if (!trimmed.isBlank()) {
                dirs.add(Path.of(trimmed));
            }
        }
        return dirs;
    }
}
