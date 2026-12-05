package io.github.jvmmw.debug;

/**
 * Headless timer checks turn gpuTimers on for that one process.
 * The viewer default stays off. A value already set by the caller is kept.
 */
public final class GpuTimerChecks {
    private GpuTimerChecks() {
    }

    /**
     * System property to pass into a debugCli process, or null to leave it unset.
     * gl.timers and profile.sections get {@code true} unless env or {@code -D} already has a value.
     */
    public static String systemProperty(String commandLine, String existingProperty, String env) {
        if (!wantsTimers(commandLine)) {
            return null;
        }
        if (present(env)) {
            return null;
        }
        if (present(existingProperty)) {
            return existingProperty.trim();
        }
        return "true";
    }

    static boolean wantsTimers(String commandLine) {
        if (commandLine == null || commandLine.isBlank()) {
            return false;
        }
        return commandLine.contains("gl.timers") || commandLine.contains("profile.sections");
    }

    private static boolean present(String raw) {
        return raw != null && !raw.isBlank();
    }
}
