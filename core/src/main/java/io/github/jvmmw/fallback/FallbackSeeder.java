package io.github.jvmmw.fallback;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import io.github.jvmmw.settings.SettingsFileParser;

/**
 * Harvests {@code fallback=} tokens from openmw.cfg-style files and seeds a
 * {@link FallbackMap}, ported from {@code components/fallback/validate.cpp}
 * and {@code fallback.cpp} @ f4bec41 (token format
 * {@code files/openmw.cfg}).
 *
 * <p>No shipped defaults exist in the app today (no {@code *.cfg} under
 * jvm-mw), so sources are user cfg files only. Uses its own tolerant line
 * scanner rather than {@code SettingsFileParser}, which requires a
 * {@code [Category]} header and rejects duplicate keys — both fatal to
 * repeated {@code fallback=} lines. Seeding is inert until consumers are
 * swapped (parent step); first file wins via {@link FallbackMap#init}
 * putIfAbsent semantics.
 */
public final class FallbackSeeder {
    private FallbackSeeder() {
    }

    // OpenMW components/fallback/validate.cpp:258-268 @ f4bec41
    // (first-comma split and sep guards; `fallback=` prefix strip is the
    // Java cfg-line adaptation, see class javadoc.)
    public static String tokenFromLine(String line) {
        if (line == null) {
            return null;
        }
        String trimmed = SettingsFileParser.trim(line);
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return null;
        }
        if (!trimmed.startsWith("fallback")) {
            return null;
        }
        int i = "fallback".length();
        while (i < trimmed.length()
                && (trimmed.charAt(i) == ' ' || trimmed.charAt(i) == '\t')) {
            i++;
        }
        if (i >= trimmed.length() || trimmed.charAt(i) != '=') {
            return null;
        }
        String value = SettingsFileParser.trim(trimmed.substring(i + 1));
        int sep = value.indexOf(',');
        if (sep < 1 || sep == value.length() - 1) {
            return null;
        }
        return value;
    }

    // OpenMW components/fallback/validate.cpp:249-270 @ f4bec41
    public static List<String> harvestTokens(List<String> lines) {
        List<String> tokens = new ArrayList<>();
        for (String line : lines) {
            String token = tokenFromLine(line);
            if (token != null) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    // OpenMW components/fallback/validate.cpp:249-270 @ f4bec41
    public static List<String> harvestTokens(BufferedReader reader) throws IOException {
        List<String> tokens = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            String token = tokenFromLine(line);
            if (token != null) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    // OpenMW components/fallback/fallback.cpp:18-31 @ f4bec41
    // (init classification) seeded via validate.cpp:249-270 tokens;
    // per-file validation failure is logged and skipped, never thrown.
    public static int seed(FallbackMap map, List<Path> sourcesInPriorityOrder) {
        int seeded = 0;
        for (Path source : sourcesInPriorityOrder) {
            if (source == null || !Files.isRegularFile(source)) {
                continue;
            }
            try {
                List<String> lines = Files.readAllLines(source, StandardCharsets.UTF_8);
                List<String> tokens = harvestTokens(lines);
                map.init(FallbackValidate.validate(tokens));
                seeded += tokens.size();
            } catch (IllegalArgumentException e) {
                System.err.println("Ignoring fallback file " + source + ": " + e.getMessage());
            } catch (IOException e) {
                System.err.println("Ignoring fallback file " + source + ": " + e.getMessage());
            }
        }
        return seeded;
    }

    // OpenMW files/openmw.cfg @ f4bec41 (file discovery is Java-side glue,
    // cf. resource/TestData.navmeshDb user-config roots; no upstream body.)
    public static List<Path> defaultSources(Path settingsCfg, Path dataRoot) {
        Path home = Path.of(System.getProperty("user.home", "."));
        List<Path> candidates = new ArrayList<>();
        candidates.add(home.resolve("Documents").resolve("My Games").resolve("OpenMW")
                .resolve("openmw.cfg"));
        candidates.add(home.resolve(".config").resolve("openmw").resolve("openmw.cfg"));
        candidates.add(Path.of("openmw.cfg"));
        if (dataRoot != null) {
            candidates.add(dataRoot.resolve("openmw.cfg"));
        }
        candidates.add(settingsCfg);
        List<Path> sources = new ArrayList<>();
        for (Path candidate : candidates) {
            if (candidate != null && Files.isRegularFile(candidate)) {
                sources.add(candidate);
            }
        }
        return sources;
    }
}
