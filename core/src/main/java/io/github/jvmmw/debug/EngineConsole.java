package io.github.jvmmw.debug;

import io.github.jvmmw.render.FramePasses;
import io.github.sosgames.engine.console.BuiltinConsoleModule;
import io.github.sosgames.engine.console.CommandRegistry;
import io.github.sosgames.engine.gl.GlConsoleModule;
import io.github.sosgames.engine.physics.PhysicsConsoleModule;
import io.github.sosgames.engine.threed.RenderConsoleModule;
import io.github.sosgames.engine.threed.RenderProbe;

/**
 * Engine console wired into the headless debug CLI. Commands are help,
 * engine.info, debug.vars, gl.timers, profile.sections, render.passes, and
 * physics.stats. No window. gl.timers stays unbound until the viewer has
 * created a pass timer. physics.stats stays unbound until a cell has a
 * collision world. render.passes binds a fresh frame pipeline here so the
 * headless CLI reports the pass order; item counts stay zero until the
 * viewer selects a pass.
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
        new RenderConsoleModule().register(registry);
        new PhysicsConsoleModule().register(registry);
        RenderProbe.bind(FramePasses.create());
        return registry;
    }
}
