package io.github.jvmmw.debug;

import io.github.sosgames.engine.console.BuiltinConsoleModule;
import io.github.sosgames.engine.console.CommandRegistry;
import io.github.sosgames.engine.gl.GlConsoleModule;
import io.github.sosgames.engine.physics.PhysicsConsoleModule;

/**
 * Engine console wired into the headless debug CLI. Commands are help,
 * engine.info, debug.vars, gl.timers, profile.sections, and physics.stats.
 * No window. gl.timers stays unbound until the viewer has created a pass
 * timer. physics.stats stays unbound until a cell has a collision world.
 */
public final class EngineConsole {
    private static final CommandRegistry REGISTRY = build();

    private EngineConsole() {
    }

    public static String run(String line) {
        return execute(line).json();
    }

    static CommandRegistry.Response execute(String line) {
        DebugVars.registerEngine();
        String cmd = line == null || line.isBlank() ? "help" : line.trim();
        return REGISTRY.execute(cmd);
    }

    private static CommandRegistry build() {
        CommandRegistry registry = new CommandRegistry();
        new BuiltinConsoleModule().register(registry);
        new GlConsoleModule().register(registry);
        new PhysicsConsoleModule().register(registry);
        return registry;
    }
}
