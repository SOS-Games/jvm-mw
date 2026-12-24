package io.github.jvmmw.debug;

import io.github.jvmmw.actor.ActorStats;
import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.actor.EffectInstance;
import io.github.jvmmw.actor.EffectInstances;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.EsmSkill;
import io.github.jvmmw.esm.SkillRules;
import io.github.jvmmw.esm.BarterRules;
import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.MovementRules;
import io.github.jvmmw.esm.WaterRules;
import io.github.jvmmw.render.FramePasses;
import io.github.jvmmw.render.MeshGpu;
import io.github.jvmmw.render.SceneNode;
import io.github.sosgames.engine.console.BuiltinConsoleModule;
import io.github.sosgames.engine.console.Command;
import io.github.sosgames.engine.console.CommandRegistry;
import io.github.sosgames.engine.console.CommandResult;
import io.github.sosgames.engine.console.Json;
import io.github.sosgames.engine.gl.GlConsoleModule;
import io.github.sosgames.engine.lua.LuaConsoleModule;
import io.github.sosgames.engine.physics.PhysicsConsoleModule;
import io.github.sosgames.engine.threed.RenderConsoleModule;
import io.github.sosgames.engine.threed.RenderProbe;
import io.github.sosgames.engine.ui.UiConsoleModule;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Engine console wired into the headless debug CLI. Commands are help,
 * engine.info, debug.vars, gl.timers, profile.sections, render.passes,
 * render.inspect, render.dumpTargets,
 * physics.stats, groundcover.stats, combat.ai, and barter.prices. No window. gl.timers stays unbound until the viewer has
 * created a pass timer. physics.stats stays unbound until a cell has a
 * collision world. render.passes binds a fresh frame pipeline here so the
 * headless CLI reports the pass order; item counts stay zero until the
 * viewer selects a pass.
 */
public final class EngineConsole {
    private static final CommandRegistry REGISTRY = build();

    private static java.util.function.Supplier<io.github.jvmmw.settings.SettingsStore>
        settingsStoreSupplier;

    public static void bindSettingsStore(
            java.util.function.Supplier<io.github.jvmmw.settings.SettingsStore> supplier) {
        settingsStoreSupplier = supplier;
    }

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
        new UiConsoleModule().register(registry);
        new LuaConsoleModule().register(registry);
        registry.register(new GroundcoverStatsCommand());
        registry.register(new CombatAiCommand());
        registry.register(new BarterPricesCommand());
        registry.register(new MagicSpellCommand());
        registry.register(new MagicAttributesCommand());
        registry.register(new MagicResistanceCommand());
        registry.register(new MagicSpellsCommand());
        registry.register(new MagicActiveCommand());
        registry.register(new SkillProgressionCommand());
        registry.register(new CombatContactCommand());
        registry.register(new MovementSpeedsCommand());
        registry.register(new SettingsDumpCommand());
        registry.register(new LandTilesCommand());
        registry.register(new RenderDumpTargetsCommand());
        registry.register(new RenderInspectCommand());
        registry.register(new CrimeCommand());
        registry.register(new LuaScriptsCommand());
        registry.register(new PlayerWerewolfCommand());
        registry.register(new PlayerVampireCommand());
        registry.register(new MapInfoCommand());
        registry.register(new PlayerCraftingCommand());
        registry.register(new PlayerDialogueCommand());
        registry.register(new PlayerTravelCommand());
        RenderProbe.bind(FramePasses.create());
        return registry;
    }

    /**
     * Live Lua script counts (luamanagerimp @ f4bec41): container sizes,
     * handler error count, missing/failed load lists. Unbound headless.
     */
    private static final class LuaScriptsCommand implements Command {
        @Override
        public String name() {
            return "mw.lua.scripts";
        }

        @Override
        public String description() {
            return "Lua global/local script counts and handler errors (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            LuaProbe.Snapshot snapshot = LuaProbe.snapshot();
            Json.Obj data = Json.obj()
                .put("bound", snapshot != null)
                .put("globalScripts", snapshot == null ? 0 : snapshot.globalScripts())
                .put("localObjects", snapshot == null ? 0 : snapshot.localObjects())
                .put("localScripts", snapshot == null ? 0 : snapshot.localScripts())
                .put("errorCount", snapshot == null ? 0 : snapshot.errorCount())
                .put("missingScripts", snapshot == null ? 0 : snapshot.missingScripts().size())
                .put("loadFailures", snapshot == null ? 0 : snapshot.loadFailures().size())
                .put("missingDetail", snapshot == null ? "" : String.join("; ", snapshot.missingScripts()))
                .put("failureDetail", snapshot == null ? "" : String.join("; ", snapshot.loadFailures()))
                .put("uniqueScripts", snapshot == null ? 0 : snapshot.uniqueScripts())
                .put("instances", snapshot == null ? 0 : snapshot.instances())
                .put("cacheHits", snapshot == null ? 0 : snapshot.cacheHits())
                .put("cacheMisses", snapshot == null ? 0 : snapshot.cacheMisses());
            Json.Arr slowest = Json.arr();
            if (snapshot != null) {
                for (String line : snapshot.slowestStartup()) {
                    slowest.add(line);
                }
            }
            data.put("slowestStartup", slowest);
            io.github.jvmmw.lua.LuaStageStats.Snapshot stages =
                    snapshot == null ? null : snapshot.stages();
            Json.Obj flags = Json.obj();
            Json.Obj stageRows = Json.obj();
            Json.Obj localByType = Json.obj();
            if (stages != null) {
                for (java.util.Map.Entry<String, Long> flag : stages.configByFlag().entrySet()) {
                    flags.put(flag.getKey(), flag.getValue());
                }
                for (java.util.Map.Entry<String, io.github.jvmmw.lua.LuaStageStats.StageSnapshot> stage
                        : stages.stages().entrySet()) {
                    stageRows.put(stage.getKey(), Json.obj()
                            .put("instances", stage.getValue().instances())
                            .put("uniquePaths", stage.getValue().uniquePaths()));
                }
                for (java.util.Map.Entry<String, Long> type : stages.localByType().entrySet()) {
                    localByType.put(type.getKey(), type.getValue());
                }
            }
            data.put("stages", Json.obj()
                    .put("configMs", stages == null ? 0 : stages.configMs())
                    .put("configByFlag", flags)
                    .put("byKind", stageRows)
                    .put("localByType", localByType)
                    .put("require", Json.obj()
                            .put("reads", stages == null ? 0 : stages.requireReads())
                            .put("uniquePaths", stages == null ? 0 : stages.requireUniquePaths())
                            .put("readMs", stages == null ? 0 : stages.requireReadNs() / 1_000_000L))
                    .put("activeLocalObjects", stages == null ? 0 : stages.activeLocalObjects())
                    .put("inactiveLocalObjects", stages == null ? 0 : stages.inactiveLocalObjects()));
            return CommandResult.ok(data);
        }
    }

    /**
     * Player werewolf state (npcstats.cpp:378-403 @ f4bec41): flag and
     * kill count, with on/off args driving the transformation in the
     * viewer. Unbound headless, where it only reports.
     */
    private static final class PlayerWerewolfCommand implements Command {
        @Override
        public String name() {
            return "player.werewolf";
        }

        @Override
        public String description() {
            return "Player werewolf flag and kills; args on/off/toggle transform (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            WerewolfProbe.Snapshot snapshot = WerewolfProbe.snapshot();
            boolean bound = snapshot != null;
            if (bound && args != null && !args.isEmpty()) {
                String arg = args.get(0).toLowerCase(java.util.Locale.ROOT);
                if ("on".equals(arg) || "true".equals(arg) || "1".equals(arg)) {
                    WerewolfProbe.setWerewolf(true);
                } else if ("off".equals(arg) || "false".equals(arg) || "0".equals(arg)) {
                    WerewolfProbe.setWerewolf(false);
                } else if ("toggle".equals(arg)) {
                    WerewolfProbe.setWerewolf(!snapshot.werewolf());
                }
                snapshot = WerewolfProbe.snapshot();
            }
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("werewolf", bound && snapshot.werewolf())
                .put("kills", bound ? snapshot.kills() : 0);
            return CommandResult.ok(data);
        }
    }

    /**
     * Player vampire state (Vampirism effect magnitude and clan,
     * transformation scripts Vampire_Aundae_PC onwards @ f4bec41):
     * args on [aundae|berne|quarra] / off / toggle drive the clan
     * spell set in the viewer. Unbound headless, where it only reports.
     */
    private static final class PlayerVampireCommand implements Command {
        @Override
        public String name() {
            return "player.vampire";
        }

        @Override
        public String description() {
            return "Player vampire flag and clan; args on [aundae|berne|quarra]/off/toggle (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            VampireProbe.Snapshot snapshot = VampireProbe.snapshot();
            boolean bound = snapshot != null;
            if (bound && args != null && !args.isEmpty()) {
                String arg = args.get(0).toLowerCase(java.util.Locale.ROOT);
                int clan = snapshot.clan() > 0 ? snapshot.clan() : 1;
                if (args.size() > 1) {
                    clan = switch (args.get(1).toLowerCase(java.util.Locale.ROOT)) {
                        case "berne" -> 2;
                        case "quarra" -> 3;
                        default -> 1;
                    };
                }
                if ("on".equals(arg) || "true".equals(arg) || "1".equals(arg)
                        || "aundae".equals(arg) || "berne".equals(arg) || "quarra".equals(arg)) {
                    if ("berne".equals(arg)) {
                        clan = 2;
                    } else if ("quarra".equals(arg)) {
                        clan = 3;
                    } else if ("aundae".equals(arg)) {
                        clan = 1;
                    }
                    VampireProbe.setVampire(true, clan);
                } else if ("off".equals(arg) || "false".equals(arg) || "0".equals(arg)) {
                    VampireProbe.setVampire(false, clan);
                } else if ("toggle".equals(arg)) {
                    VampireProbe.setVampire(!snapshot.vampire(), clan);
                }
                snapshot = VampireProbe.snapshot();
            }
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("vampire", bound && snapshot.vampire())
                .put("clan", bound ? snapshot.clan() : 0);
            return CommandResult.ok(data);
        }
    }

    /**
     * Live map exploration state (mwrender/localmap.cpp fog +
     * MapWindow explored cells @ f4bec41): counts for comparing
     * fog/explored/marker state in-game. Unbound headless.
     */
    private static final class MapInfoCommand implements Command {
        @Override
        public String name() {
            return "map.info";
        }

        @Override
        public String description() {
            return "Map fog/explored/marker counts (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            MapProbe.Snapshot snapshot = MapProbe.snapshot();
            boolean bound = snapshot != null;
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("explored", bound ? snapshot.exploredCells() : 0)
                .put("visitedNamed", bound ? snapshot.visitedNamed() : 0)
                .put("fogExteriorCells", bound ? snapshot.exteriorFogCells() : 0)
                .put("fogInteriorCells", bound ? snapshot.interiorFogCells() : 0)
                .put("fogInteriorSegments", bound ? snapshot.interiorFogSegments() : 0)
                .put("customMarkers", bound ? snapshot.customMarkers() : 0)
                .put("globalBuilt", bound && snapshot.globalBuilt())
                .put("overlayVersion", bound ? snapshot.overlayVersion() : 0);
            return CommandResult.ok(data);
        }
    }

    /**
     * Live crafting state for the brew/repair/recharge/self-enchant
     * rolls (alchemy.cpp:339-346, repair.cpp:50 @ f4bec41): crafting
     * skill values and progress, the attributes and fatigue term the
     * rolls read, and the derived alchemy factor and repair chance.
     * Unbound headless, where it only reports zeroes.
     */
    private static final class PlayerCraftingCommand implements Command {
        @Override
        public String name() {
            return "player.crafting";
        }

        @Override
        public String description() {
            return "Player crafting skills, progress, and roll terms (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            CraftingProbe.Snapshot snapshot = CraftingProbe.snapshot();
            boolean bound = snapshot != null;
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("alchemy", bound ? snapshot.alchemy() : 0)
                .put("enchant", bound ? snapshot.enchant() : 0)
                .put("armorer", bound ? snapshot.armorer() : 0)
                .put("acrobatics", bound ? snapshot.acrobatics() : 0)
                .put("alchemyProgress", bound ? snapshot.alchemyProgress() : 0d)
                .put("enchantProgress", bound ? snapshot.enchantProgress() : 0d)
                .put("armorerProgress", bound ? snapshot.armorerProgress() : 0d)
                .put("acrobaticsProgress", bound ? snapshot.acrobaticsProgress() : 0d)
                .put("strength", bound ? snapshot.strength() : 0)
                .put("intelligence", bound ? snapshot.intelligence() : 0)
                .put("luck", bound ? snapshot.luck() : 0)
                .put("fatigueTerm", bound ? snapshot.fatigueTerm() : 0d)
                .put("alchemyFactor", bound ? snapshot.alchemyFactor() : 0d)
                .put("repairChanceX", bound ? snapshot.repairChanceX() : 0d);
            return CommandResult.ok(data);
        }
    }

    /**
     * Live dialogue session state (dialoguemanagerimp.cpp @ f4bec41):
     * known-topic count/sample, the weather code and player identity
     * the live filter reads, and faction ranks. Unbound headless,
     * where it only reports zeroes.
     */
    private static final class PlayerDialogueCommand implements Command {
        @Override
        public String name() {
            return "player.dialogue";
        }

        @Override
        public String description() {
            return "Known topics, weather code, player race/gender, faction ranks (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            DialogueProbe.Snapshot snapshot = DialogueProbe.snapshot();
            boolean bound = snapshot != null;
            String sample = "";
            String ranks = "";
            if (bound) {
                sample = String.join(",", snapshot.knownTopicsSample());
                java.util.List<String> pairs = new java.util.ArrayList<>();
                snapshot.factionRanks().entrySet().stream()
                    .sorted(java.util.Map.Entry.comparingByKey())
                    .forEach(e -> pairs.add(e.getKey() + "=" + e.getValue()));
                ranks = String.join(",", pairs);
            }
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("knownTopics", bound ? snapshot.knownTopicCount() : 0)
                .put("knownTopicsSample", sample)
                .put("weather", bound ? snapshot.weather() : 0)
                .put("playerRace", bound ? snapshot.playerRace() : "")
                .put("playerFemale", bound && snapshot.playerFemale())
                .put("factionRanks", ranks);
            return CommandResult.ok(data);
        }
    }

    /**
     * Live travel destinations for the talking actor
     * (travelwindow.cpp @ f4bec41): label|price|hours rows,
     * interior-merchant flag, and player gold. Unbound headless.
     */
    private static final class PlayerTravelCommand implements Command {
        @Override
        public String name() {
            return "player.travel";
        }

        @Override
        public String description() {
            return "Priced travel destinations for the talking actor (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            TravelProbe.Snapshot snapshot = TravelProbe.snapshot();
            boolean bound = snapshot != null;
            Json.Obj data = Json.obj()
                .put("bound", bound)
                .put("merchantInterior", bound && snapshot.merchantInterior())
                .put("playerGold", bound ? snapshot.playerGold() : 0)
                .put("destinations", bound ? String.join(";", snapshot.entries()) : "");
            return CommandResult.ok(data);
        }
    }

    /**
     * Live groundcover counts (batch next25): loaded instances/chunks for
     * the current exterior plus last-frame merged draws. Unbound outside
     * the viewer, but the DebugVars statics always report.
     */
    private static final class GroundcoverStatsCommand implements Command {
        @Override
        public String name() {
            return "groundcover.stats";
        }

        @Override
        public String description() {
            return "Groundcover instances/chunks and last-frame draws (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            GroundcoverProbe.Snapshot snapshot = GroundcoverProbe.snapshot();
            Json.Obj data = Json.obj()
                .put("bound", snapshot != null)
                .put("enabled", DebugVars.groundcover)
                .put("density", (double) DebugVars.groundcoverDensity)
                .put("renderingDistance", (double) DebugVars.groundcoverRenderingDistance)
                .put("instances", snapshot == null ? 0 : snapshot.instances)
                .put("chunks", snapshot == null ? 0 : snapshot.chunks)
                .put("draws", snapshot == null ? 0 : snapshot.draws)
                .put("tris", snapshot == null ? 0 : snapshot.tris);
            return CommandResult.ok(data);
        }
    }

    /**
     * Live player crime state (mechanicsmanagerimp.cpp @ f4bec41):
     * bounty, crime-id counters, and witness/stolen memory sizes.
     * Unbound outside the viewer (zeros, bound=false).
     */
    /**
     * Per-tile land mesh summary (renderer debugging): attached meshes
     * per tile split by detail class (coarse stride-4 vs full), additive
     * merged chunks, and triangles. Empty outside the viewer.
     */
    private static final class LandTilesCommand implements Command {
        @Override
        public String name() {
            return "land.tiles";
        }

        @Override
        public String description() {
            return "Land tiles with attached meshes (meshes, coarse, full, additive, tris per tile)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            java.util.List<String> lines = io.github.jvmmw.render.LandMesh.dumpTileLines();
            Json.Arr tiles = Json.arr();
            for (String line : lines) {
                tiles.add(line);
            }
            Json.Obj data = Json.obj().put("tileCount", lines.size()).put("tiles", tiles);
            return CommandResult.ok(data);
        }
    }

    /**
     * One-command dump of every render target: at the end of the next
     * viewer frame ForwardRenderer writes scene, reflection,
     * refraction (+depth), and shadow-depth PNGs under build/.
     */
    private static final class RenderDumpTargetsCommand implements Command {
        @Override
        public String name() {
            return "render.dumpTargets";
        }

        @Override
        public String description() {
            return "Dump all render targets (scene, reflection, refraction, depths, shadow) to build/ next frame";
        }

        @Override
        public CommandResult execute(List<String> args) {
            RenderInspectProbe.requestDump();
            Json.Arr files = Json.arr();
            for (String file : RenderInspectProbe.TARGET_FILES) {
                files.add("build/" + file);
            }
            Json.Obj data = Json.obj()
                .put("queued", true)
                .put("dir", "build")
                .put("files", files);
            return CommandResult.ok(data);
        }
    }

    /**
     * Trace one placed object through the frame passes. With a refId
     * argument (exact or substring) that object is traced; with no
     * argument the crosshair object is traced, or the current trace is
     * reported when one is active. The report lists the subtree's
     * meshes by pass bucket, the passes that drew it last frame with
     * draw/triangle counts, and one detail line per draw (program,
     * textures, blend/depth state).
     */
    private static final class RenderInspectCommand implements Command {
        @Override
        public String name() {
            return "render.inspect";
        }

        @Override
        public String description() {
            return "render.inspect [off|<refId>]: trace one object; no arg = crosshair object or current trace. "
                + "Reports mesh buckets, per-pass draws, and per-draw detail lines from the last frame";
        }

        @Override
        public CommandResult execute(List<String> args) {
            Json.Obj data = Json.obj();
            if (!args.isEmpty()) {
                String arg = args.get(0);
                if (arg.equalsIgnoreCase("off") || arg.equalsIgnoreCase("clear")
                        || arg.equalsIgnoreCase("stop")) {
                    RenderInspectProbe.clearTrace();
                    data.put("traced", false);
                    return CommandResult.ok(data);
                }
                SceneNode root = RenderInspectProbe.resolveRefId(arg);
                if (root == null) {
                    data.put("traced", false)
                        .put("error", "no placed object matching '" + arg
                            + "' in the loaded cell (viewer only)");
                    return CommandResult.ok(data);
                }
                RenderInspectProbe.trace(root, arg);
            } else if (!RenderInspectProbe.tracing()) {
                SceneNode root = RenderInspectProbe.resolveCrosshair();
                if (root == null) {
                    data.put("traced", false)
                        .put("error", "no object under the crosshair (viewer only); "
                            + "aim at an object, or pass a refId");
                    return CommandResult.ok(data);
                }
                RenderInspectProbe.trace(root, RenderInspectProbe.resolveCrosshairLabel());
            }

            SceneNode root = RenderInspectProbe.tracedRoot();
            data.put("traced", true)
                .put("label", RenderInspectProbe.tracedLabel())
                .put("node", root.name);
            data.put("meshes", subtreeSummary(root));

            RenderInspectProbe.Snapshot snapshot = RenderInspectProbe.snapshot();
            data.put("frame", snapshot.frame());
            Json.Obj passes = Json.obj();
            for (int slot = 0; slot < RenderInspectProbe.SLOTS; slot++) {
                int slotDraws = snapshot.draws()[slot];
                if (slotDraws > 0) {
                    passes.put(RenderInspectProbe.PASS_NAMES[slot], Json.obj()
                        .put("draws", slotDraws)
                        .put("tris", snapshot.tris()[slot]));
                }
            }
            data.put("passes", passes);
            Json.Arr events = Json.arr();
            for (RenderInspectProbe.Event event : snapshot.events()) {
                events.add(Json.obj()
                    .put("pass", RenderInspectProbe.PASS_NAMES[event.pass()])
                    .put("node", event.node())
                    .put("detail", event.detail()));
            }
            data.put("events", events)
                .put("droppedEvents", snapshot.droppedEvents())
                .put("note", "passes and events are from the last completed frame; re-run to refresh");
            return CommandResult.ok(data);
        }

        /** Mesh counts by the bucket the render walk assigns each mesh. */
        private static Json.Obj subtreeSummary(SceneNode root) {
            int nodes = 0;
            int terrain = 0;
            int solid = 0;
            int cutout = 0;
            int alpha = 0;
            int water = 0;
            int sky = 0;
            int tris = 0;
            ArrayDeque<SceneNode> stack = new ArrayDeque<>();
            stack.push(root);
            while (!stack.isEmpty()) {
                SceneNode node = stack.pop();
                nodes++;
                if (!node.skipMeshes) {
                    for (int i = 0; i < node.meshes.size(); i++) {
                        MeshGpu mesh = node.meshes.get(i).mesh;
                        tris += mesh.indexCount / 3;
                        if (mesh.waterShader) {
                            water++;
                        } else if (mesh.skyShader) {
                            sky++;
                        } else if (mesh.terrainPass) {
                            terrain++;
                        } else if (mesh.alphaBlend) {
                            alpha++;
                        } else if (mesh.alphaTest) {
                            cutout++;
                        } else {
                            solid++;
                        }
                    }
                }
                for (int i = 0; i < node.children.size(); i++) {
                    stack.push(node.children.get(i));
                }
            }
            return Json.obj()
                .put("nodes", nodes)
                .put("terrain", terrain)
                .put("opaqueSolid", solid)
                .put("opaqueCutout", cutout)
                .put("alpha", alpha)
                .put("water", water)
                .put("sky", sky)
                .put("total", terrain + solid + cutout + alpha + water + sky)
                .put("tris", tris);
        }
    }

    private static final class SettingsDumpCommand implements Command {
        @Override
        public String name() {
            return "settings.dump";
        }

        @Override
        public String description() {
            return "SettingsStore user values and [Game] content (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            io.github.jvmmw.settings.SettingsStore store =
                settingsStoreSupplier == null ? null : settingsStoreSupplier.get();
            Json.Obj data = Json.obj().put("bound", store != null);
            if (store != null) {
                java.util.Map<io.github.jvmmw.settings.SettingsStore.SettingKey, String> user =
                    new java.util.TreeMap<>(store.userSettings());
                Json.Arr entries = Json.arr();
                for (var entry : user.entrySet()) {
                    entries.add(Json.obj()
                        .put("category", entry.getKey().category())
                        .put("name", entry.getKey().setting())
                        .put("value", entry.getValue()));
                }
                data.put("userCount", user.size()).put("entries", entries);
                Json.Arr content = Json.arr();
                if (store.getUserString("content", "Game") != null) {
                    for (String item : store.getStringArray("content", "Game")) {
                        content.add(item);
                    }
                }
                data.put("gameContent", content);
            }
            return CommandResult.ok(data);
        }
    }

    private static final class CrimeCommand implements Command {
        @Override
        public String name() {
            return "crime";
        }

        @Override
        public String description() {
            return "Player bounty, crime ids, witness and stolen counts (bound only in the viewer)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            CrimeProbe.Snapshot snapshot = CrimeProbe.snapshot();
            Json.Obj data = Json.obj()
                .put("bound", snapshot != null)
                .put("enabled", DebugVars.crime)
                .put("bounty", snapshot == null ? 0 : snapshot.bounty())
                .put("currentCrimeId", snapshot == null ? 0 : snapshot.currentCrimeId())
                .put("paidCrimeId", snapshot == null ? 0 : snapshot.paidCrimeId())
                .put("witnesses", snapshot == null ? 0 : snapshot.witnesses())
                .put("stolenItems", snapshot == null ? 0 : snapshot.stolenItems());
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW combat AI ports (aicombat.cpp and
     * aicombataction.cpp @ f4bec41): GMST-backed constants and sample
     * outputs of the pure rating/aim helpers, so the values can be
     * compared against OpenMW without a fight running.
     */
    private static final class CombatAiCommand implements Command {
        @Override
        public String name() {
            return "combat.ai";
        }

        @Override
        public String description() {
            return "OpenMW combat AI parity constants and sample ratings";
        }

        @Override
        public CommandResult execute(List<String> args) {
            float[] aim = new float[3];
            CombatRules.aimDirToMovingTarget(0f, 0f, -100f, -5f, 0f, -100f, 5f, 0f, -100f,
                CombatRules.AI_REACTION_TIME, 3000f, aim);
            float bias0 = CombatRules.fightDistanceBias(0f);
            Json.Obj data = Json.obj()
                .put("fCombatDistance", CombatRules.COMBAT_DISTANCE)
                .put("fHandToHandReach", (double) CombatRules.HAND_TO_HAND_REACH)
                .put("suggestTouch", (double) CombatRules.suggestCombatRange(true))
                .put("suggestRanged", (double) CombatRules.suggestCombatRange(false))
                .put("fightBias0", (double) bias0)
                .put("fightBias4000", (double) CombatRules.fightDistanceBias(4000f))
                .put("maxDistMelee15", (double) CombatRules.maxAttackDistance(1.5f, false, 1f, false, 0f, false, false))
                .put("maxDistRangedAmmo12", (double) CombatRules.maxAttackDistance(1.0f, true, 1.2f, false, 0f, false, false))
                .put("fleeFullHealth30", (double) CombatRules.vanillaRateFlee(30, 1.0f, 5, true, true, false, bias0))
                .put("fleeHalfHealth30", (double) CombatRules.vanillaRateFlee(30, 0.5f, 5, true, true, false, bias0))
                // Vanilla action ratings (weaponpriority.cpp:173-209,
                // spellpriority.cpp:733-757 @ f4bec41): melee skill 50,
                // armor 5 gives 15; ranged with ammo gives 30, 8 vs a
                // swimming enemy; spell chance 50 rates 150 touch, 250
                // target, 0 target vs a swimming enemy.
                .put("rateMeleeSample", (double) CombatRules.vanillaRateWeaponAndAmmo(
                    true, false, 10, 8, 6, false, 0, 50, 5.0, false))
                .put("rateRangedSample", (double) CombatRules.vanillaRateWeaponAndAmmo(
                    true, true, 6, 3, 2, true, 4, 50, 5.0, false))
                .put("rateRangedSwimSample", (double) CombatRules.vanillaRateWeaponAndAmmo(
                    true, true, 6, 3, 2, true, 4, 50, 5.0, true))
                .put("rateSpellTouchSample", (double) CombatRules.vanillaRateSpell(false, 50.0, false))
                .put("rateSpellTargetSample", (double) CombatRules.vanillaRateSpell(true, 50.0, false))
                .put("rateSpellTargetSwimSample", (double) CombatRules.vanillaRateSpell(true, 50.0, true))
                .put("fleeDecisionBeats50", CombatRules.makeFleeDecision(120f, 50f, false))
                .put("fleeDecisionTie100", CombatRules.makeFleeDecision(100f, 100f, false))
                .put("fleeDecisionSummons", CombatRules.makeFleeDecision(0f, 0f, true))
                // Full ratings (weaponpriority.cpp:22-171 @ f4bec41):
                // melee LongBlade skill 80 rates 20.8333; bow skill 60
                // with arrows rates 97.5, without arrows 0.
                .put("rateWeaponMelee", (double) rateWeaponSample())
                .put("rateWeaponBowArrows", (double) rateBowSample(true))
                .put("rateWeaponBowNoArrows", (double) rateBowSample(false))
                .put("canFightInReach", CombatRules.canFight(false, false, false, false,
                    192f, 180f, 0f, true, false, false, false, false, true, false,
                    0f, 0f, true, 0f, true, false, false, false, 50f))
                .put("canFightLevitatingHigh", CombatRules.canFight(false, false, false, false,
                    192f, 430f, 500f, false, false, false, false, false, true, true,
                    0f, 500f, true, 100f, true, false, false, false, 50f))
                .put("aiCooldownRoll50", (double) CombatRules.aiAttackCooldownSeconds(0.1f, 50))
                .put("aimLeadX", (double) aim[0])
                .put("aimLeadZ", (double) aim[2])
                // OpenMW combat.cpp melee values (vanilla GMSTs) @ f4bec41.
                .put("koDamageMult", CombatRules.KO_DAMAGE_MULT)
                .put("combatInvisoMult", CombatRules.COMBAT_INVISO_MULT)
                .put("handToHandHealthPer", CombatRules.HAND_TO_HAND_HEALTH_PER)
                .put("elementalShieldMult", CombatRules.ELEMENTAL_SHIELD_MULT)
                .put("fatigueTermFull", CombatRules.fatigueTerm(100, 100))
                .put("fatigueTermOverFull", CombatRules.fatigueTerm(150, 100))
                .put("fatigueTermZeroBase", CombatRules.fatigueTerm(50, 0))
                .put("handToHandSample", CombatRules.handToHandDamage(50, 40, 1.0, false))
                .put("handToHandHealthSample", CombatRules.handToHandDamage(50, 40, 1.0, true))
                .put("shieldSample", CombatRules.elementalShieldDamage(20, 50, 50, 50, 100, 100, 0, 0))
                // Item condition, charge, water, awareness, and reaction
                // samples (combat.cpp:410-470, spellcasting.cpp:303-336,
                // worldimp.cpp:2095-2134, mechanicsmanagerimp.cpp:1612-1683,
                // timer.hpp:24-34 @ f4bec41).
                .put("wearFull100Hit10", CombatRules.reducedWeaponCondition(100, 10.0, true))
                .put("wearMiss", CombatRules.reducedWeaponCondition(100, 999.0, false))
                .put("normalizedHalf", CombatRules.itemHealthNormalized(conditionSword(),
                    conditionInstance(50)))
                .put("weaponDamageHalfCondition", CombatRules.weaponDamage(conditionSword(), 0, 1.0, 50, 0.5))
                .put("shieldWearSample", CombatRules.shieldWornCondition(100, 10.9))
                .put("armorWearDeltaSample", CombatRules.armorWearDelta(100.0, 75.2))
                .put("chargeSpendLadderLeft", chargeLadderLeft())
                .put("chargeRefusedLeft", chargeRefusedLeft())
                .put("chargeNormalizedSample", (double) MagicRules.normalizedEnchantCharge(92f, 115f))
                .put("rechargeSample", (double) MagicRules.rechargedCharge(10f, 115f, 2f))
                .put("swimFeetMinus200", WaterRules.isSwimming(-200f, 64f, -1f, true))
                .put("wadingFeetMinus40", WaterRules.isWading(-40f, 64f, -1f, true))
                .put("swimmingFeetMinus40", WaterRules.isSwimming(-40f, 64f, -1f, true))
                .put("awarenessFrontalRoll33", awarenessSample(33, 1f))
                .put("awarenessFrontalRoll34", awarenessSample(34, 1f))
                .put("awarenessBehindRoll61", awarenessSample(61, -1f))
                .put("awarenessBehindRoll62", awarenessSample(62, -1f))
                .put("aggressiveFight90Dist2000", CombatRules.isAggressive(90,
                    CombatRules.fightDistanceBias(2000f), CombatRules.fightDispositionBias(50f), false, false))
                .put("aggressiveFight90Dist2001", CombatRules.isAggressive(90,
                    CombatRules.fightDistanceBias(2001f), CombatRules.fightDispositionBias(50f), false, false))
                .put("reactionTicksToFireRoll0", reactionTicks(0.1f))
                .put("reactionTicksToFireRoll99", reactionTicks(1.0f));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW barter ports (getBarterOffer in
     * mechanicsmanagerimp.cpp:574-601 and haggle in tradewindow.cpp:48-116
     * @ f4bec41): vanilla GMSTs and sample prices at mirrored stats, so the
     * numbers can be compared against OpenMW without a merchant open.
     */
    private static final class BarterPricesCommand implements Command {
        @Override
        public String name() {
            return "barter.prices";
        }

        @Override
        public String description() {
            return "OpenMW barter prices and haggle samples at vanilla GMSTs";
        }

        @Override
        public CommandResult execute(List<String> args) {
            Json.Obj data = Json.obj()
                .put("fBargainOfferBase", (double) BarterRules.BARGAIN_OFFER_BASE)
                .put("fBargainOfferMulti", (double) BarterRules.BARGAIN_OFFER_MULTI)
                .put("fDispositionMod", (double) BarterRules.DISPOSITION_MOD)
                .put("barterSuccessDisposition", (double) BarterRules.BARTER_SUCCESS_DISPOSITION)
                .put("barterFailDisposition", (double) BarterRules.BARTER_FAIL_DISPOSITION)
                .put("offerCapFraction", (double) BarterRules.OFFER_CAP_FRACTION)
                // Mirrored 50s at full fatigue: terms cancel, buy 1000, sell 500.
                .put("buyMirrored50", (double) BarterRules.buyPrice(1000, 50, 50, 50, 50, 50, 50, 50, 1.25f, 1.25f, false))
                .put("sellMirrored50", (double) BarterRules.sellPrice(1000, 50, 50, 50, 50, 50, 50, 50, 1.25f, 1.25f, false))
                // Player Mercantile 50 rest zero: rested raw 687 held at the 750 cap, tired (0.75) 812.
                .put("buySkill50Rested", (double) BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0, 1.25f, 1.25f, false))
                .put("buySkill50Tired", (double) BarterRules.buyPrice(1000, 50, 0, 50, 0, 0, 0, 0, 0.75f, 1.25f, false))
                // Offer caps bind at 750 of a 1000 base.
                .put("buyCapped", (double) BarterRules.buyPrice(1000, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false))
                .put("sellCapped", (double) BarterRules.sellPrice(1000, 100, 0, 100, 100, 50, 0, 0, 1.25f, 1.25f, false))
                .put("creatureBuyBase", (double) BarterRules.buyPrice(1000, 50, 50, 50, 50, 50, 50, 50, 1.25f, 1.25f, true))
                // Haggle: demanding 110 against 100 with Mercantile 50 accepts through roll 64.
                .put("haggleAccept64", BarterRules.haggle(110, 100, true, 50, 50, 0, 0, 0, 0, 0, 1f, 1f, 64))
                .put("haggleReject65", BarterRules.haggle(110, 100, true, 50, 50, 0, 0, 0, 0, 0, 1f, 1f, 65))
                .put("skillGain110vs100", (double) BarterRules.mercantileSkillGain(110, 100))
                // Derived disposition (mechanicsmanagerimp.cpp:486-572
                // @ f4bec41): neutral 50, personality 70 gives 60,
                // diseased and weapon drawn gives 35, charm 12.5 gives 62.
                .put("derivedDispNeutral", (double) BarterRules.derivedDisposition(
                    50, 0, false, 50, 0f, 0, 0, false, false, 0f))
                .put("derivedDispPersonality70", (double) BarterRules.derivedDisposition(
                    50, 0, false, 70, 0f, 0, 0, false, false, 0f))
                .put("derivedDispDiseasedDrawn", (double) BarterRules.derivedDisposition(
                    50, 0, false, 50, 0f, 0, 0, true, true, 0f))
                .put("derivedDispCharm", (double) BarterRules.derivedDisposition(
                    50, 0, false, 50, 0f, 0, 0, false, false, 12.5f));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW spell ports (spellutil.cpp,
     * spellcasting.cpp, spellresistance.cpp @ f4bec41): sample costs,
     * chances, potion value, enchantment charge, and an ingredient
     * roll, so the numbers can be compared against OpenMW directly.
     */
    private static final class MagicSpellCommand implements Command {
        @Override
        public String name() {
            return "magic.spell";
        }

        @Override
        public String description() {
            return "OpenMW spell cost, chance, potion, enchantment, and ingredient samples";
        }

        @Override
        public CommandResult execute(List<String> args) {
            EsmMagicEffect mgef = new EsmMagicEffect();
            mgef.baseCost = 10f;
            mgef.school = 0;
            EsmMagicEffect[] mgefs = new EsmMagicEffect[15];
            mgefs[14] = mgef;
            EsmEffect line = new EsmEffect(14, -1, -1, 2, 0, 5, 10, 10);
            EsmSpell spell = new EsmSpell();
            spell.type = EsmSpell.TYPE_SPELL;
            spell.flags = EsmSpell.AUTOCALC;
            spell.effects.add(line);
            EsmEnchantment enchant = new EsmEnchantment();
            enchant.type = EsmEnchantment.WHEN_STRIKES;
            enchant.flags = EsmEnchantment.AUTOCALC;
            enchant.effects.add(new EsmEffect(14, -1, -1, 2, 0, 5, 10, 10));
            int[] schools = {40, 40, 40, 40, 40, 40};
            EsmMagicEffect ingredientMgef = new EsmMagicEffect();
            ingredientMgef.baseCost = 1f;
            MagicRules.IngredientRoll roll = MagicRules.rollIngredientEffect(75, -1, -1,
                ingredientMgef, 100, 40, 40, 40, 1.25, 0);
            Json.Obj data = Json.obj()
                .put("effectCostGameSpell", (double) MagicRules.effectCost(line, mgef, MagicRules.COST_GAME_SPELL))
                .put("effectCostPlayerSpell", (double) MagicRules.effectCost(line, mgef, MagicRules.COST_PLAYER_SPELL))
                .put("effectCostGamePotion", (double) MagicRules.effectCost(line, mgef, MagicRules.COST_GAME_POTION))
                .put("spellCostSample", (double) MagicRules.spellCost(spell, mgefs))
                .put("potionValueSample", (double) MagicRules.potionValue(spell.effects, mgefs))
                .put("enchantChargeSample", (double) MagicRules.enchantmentCharge(enchant, mgefs))
                .put("enchantCastCostSkill30", (double) MagicRules.effectiveEnchantmentCastCost(37.5f, 30))
                .put("enchantCastCostSkill5", (double) MagicRules.effectiveEnchantmentCastCost(37.5f, 5))
                .put("baseCastChance", MagicRules.baseCastChance(spell, mgefs, schools, 40, 40))
                .put("uncappedRested", MagicRules.uncappedCastChance(spell, mgefs, schools, 40, 40, 1.25, 0, 0, 100, false, true))
                .put("uncappedNoMagickaChecked", MagicRules.uncappedCastChance(spell, mgefs, schools, 40, 40, 1.25, 0, 0, 10, true, true))
                .put("uncappedNoMagickaUnchecked", MagicRules.uncappedCastChance(spell, mgefs, schools, 40, 40, 1.25, 0, 0, 10, false, true))
                .put("uncappedSilenced", MagicRules.uncappedCastChance(spell, mgefs, schools, 40, 40, 1.25, 0, 10, 100, false, true))
                .put("ingredientDuration", roll == null ? -1.0 : (double) roll.duration)
                .put("ingredientMagnitude", roll == null ? -1.0 : (double) roll.magnitude)
                .put("spellIncreasesSkill", MagicRules.spellIncreasesSkill(spell))
                .put("protectionRoll50of50", MagicRules.protectionSucceeds(50, 50))
                .put("protectionRoll49of50", MagicRules.protectionSucceeds(49, 50));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW attribute and skill effect ports
     * (spelleffects.cpp kinds and stat.cpp pools @ f4bec41): a scripted
     * sequence on fresh pools. Attributes base 40, Destruction base 30.
     * Fortify Strength 10 and Drain Intelligence 15 run 5s; Damage
     * Willpower 55 is capped at the modified 40; Damage Destruction 20
     * lands under a Fortify Destruction 15. Two Agility fortifies from
     * different sources overlap, and a Speed pool with modifier 5 takes
     * a 12 point fortify reversal into damage.
     */
    private static final class MagicAttributesCommand implements Command {
        @Override
        public String name() {
            return "magic.attributes";
        }

        @Override
        public String description() {
            return "OpenMW attribute and skill effect pool samples (damage, drain, fortify, restore)";
        }

        private static EsmMagicEffect mgef(int index, int flags) {
            EsmMagicEffect mgef = new EsmMagicEffect();
            mgef.index = index;
            mgef.flags = flags;
            return mgef;
        }

        @Override
        public CommandResult execute(List<String> args) {
            EsmMagicEffect[] mgefs = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
            // Legacy hardcoded MEDT flags (loadmgef.cpp @ f4bec41).
            mgefs[MagicRules.EFFECT_DRAIN_ATTRIBUTE] = mgef(MagicRules.EFFECT_DRAIN_ATTRIBUTE, 0x11d2);
            mgefs[MagicRules.EFFECT_DRAIN_SKILL] = mgef(MagicRules.EFFECT_DRAIN_SKILL, 0x11d1);
            mgefs[MagicRules.EFFECT_DAMAGE_ATTRIBUTE] = mgef(MagicRules.EFFECT_DAMAGE_ATTRIBUTE, 0x1d2);
            mgefs[MagicRules.EFFECT_DAMAGE_SKILL] = mgef(MagicRules.EFFECT_DAMAGE_SKILL, 0x1d1);
            mgefs[MagicRules.EFFECT_RESTORE_ATTRIBUTE] = mgef(MagicRules.EFFECT_RESTORE_ATTRIBUTE, 0x1c2);
            mgefs[MagicRules.EFFECT_RESTORE_SKILL] = mgef(MagicRules.EFFECT_RESTORE_SKILL, 0x1c1);
            mgefs[MagicRules.EFFECT_FORTIFY_ATTRIBUTE] = mgef(MagicRules.EFFECT_FORTIFY_ATTRIBUTE, 0x11c2);
            mgefs[MagicRules.EFFECT_FORTIFY_SKILL] = mgef(MagicRules.EFFECT_FORTIFY_SKILL, 0x11c1);
            ActorStats stats = ActorStats.empty(true);
            for (int i = 0; i < stats.attributes.length; i++) {
                stats.attributes[i].setBase(40);
            }
            stats.skills[10].setBase(30);
            ActorVitals vitals = ActorVitals.person();
            List<EffectInstance> list = new ArrayList<>();
            MagicRules.Caster caster = new MagicRules.Caster(40, 40, 1.0, 100);
            MagicRules.Target self = new MagicRules.Target(40, 40, 1.0, 100, true);
            int[] noRolls = {0};
            float[] noResistRolls = {0f};
            EffectInstances.applyLines(list, List.of(
                new EsmEffect(MagicRules.EFFECT_FORTIFY_ATTRIBUTE, -1, 0, 0, 0, 5, 10, 10),
                new EsmEffect(MagicRules.EFFECT_DRAIN_ATTRIBUTE, -1, 1, 0, 0, 5, 15, 15),
                new EsmEffect(MagicRules.EFFECT_DAMAGE_ATTRIBUTE, -1, 2, 0, 0, 0, 55, 55),
                new EsmEffect(MagicRules.EFFECT_FORTIFY_SKILL, 10, -1, 0, 0, 5, 15, 15),
                new EsmEffect(MagicRules.EFFECT_DAMAGE_SKILL, 10, -1, 0, 0, 0, 20, 20)),
                mgefs, "script1", caster, self, new int[]{0, 0, 0, 0, 0}, new float[]{0f, 0f, 0f, 0f, 0f});
            EffectInstances.tick(list, vitals, stats, 0f, true, null);
            double strDuring = stats.modifiedAttribute(0);
            double intDuring = stats.modifiedAttribute(1);
            double wilAfterDamage = stats.modifiedAttribute(2);
            double destrDuring = stats.modifiedSkill(10);
            EffectInstances.applyLines(list, List.of(
                new EsmEffect(MagicRules.EFFECT_RESTORE_ATTRIBUTE, -1, 2, 0, 0, 0, 10, 10)),
                mgefs, "script1", caster, self, noRolls, noResistRolls);
            EffectInstances.tick(list, vitals, stats, 0f, true, null);
            double wilAfterRestore = stats.modifiedAttribute(2);
            for (int i = 0; i < 5; i++) {
                EffectInstances.tick(list, vitals, stats, 1f, true, null);
            }
            double strAfter = stats.modifiedAttribute(0);
            double intAfter = stats.modifiedAttribute(1);
            double destrAfterFortifyExpiry = stats.modifiedSkill(10);
            EffectInstances.applyLines(list, List.of(
                new EsmEffect(MagicRules.EFFECT_FORTIFY_ATTRIBUTE, -1, 3, 0, 0, 3, 30, 30)),
                mgefs, "script-g", caster, self, noRolls, noResistRolls);
            EffectInstances.applyLines(list, List.of(
                new EsmEffect(MagicRules.EFFECT_FORTIFY_ATTRIBUTE, -1, 3, 0, 0, 10, 20, 20)),
                mgefs, "script-h", caster, self, noRolls, noResistRolls);
            EffectInstances.tick(list, vitals, stats, 0f, true, null);
            double agiDuring = stats.modifiedAttribute(3);
            for (int i = 0; i < 3; i++) {
                EffectInstances.tick(list, vitals, stats, 1f, true, null);
            }
            double agiAfterFirstExpiry = stats.modifiedAttribute(3);
            for (int i = 0; i < 7; i++) {
                EffectInstances.tick(list, vitals, stats, 1f, true, null);
            }
            double agiAfter = stats.modifiedAttribute(3);
            EffectInstances.applyLines(list, List.of(
                new EsmEffect(MagicRules.EFFECT_RESTORE_SKILL, 10, -1, 0, 0, 0, 4, 4)),
                mgefs, "script1", caster, self, noRolls, noResistRolls);
            EffectInstances.tick(list, vitals, stats, 0f, true, null);
            double destrAfterRestore = stats.modifiedSkill(10);
            stats.attributes[4].setModifier(5);
            stats.attributes[4].setModifier(stats.attributes[4].getModifier() - 12);
            // Aggregated pool sample (magiceffects.cpp @ f4bec41): two
            // 0.1 rolls merge-truncate to 204/1024.
            EffectInstance aggA = new EffectInstance();
            aggA.effectId = MagicRules.EFFECT_FIRE_DAMAGE;
            aggA.skill = -1;
            aggA.attribute = -1;
            aggA.lastRolled = 0.1f;
            EffectInstance aggB = new EffectInstance();
            aggB.effectId = MagicRules.EFFECT_FIRE_DAMAGE;
            aggB.skill = -1;
            aggB.attribute = -1;
            aggB.lastRolled = 0.1f;
            double aggPair = io.github.jvmmw.actor.MagicEffects.magnitudeOf(
                List.of(aggA, aggB), MagicRules.EFFECT_FIRE_DAMAGE);
            Json.Obj data = Json.obj()
                .put("strDuring", strDuring)
                .put("strAfter", strAfter)
                .put("intDuring", intDuring)
                .put("intAfter", intAfter)
                .put("wilAfterDamage", wilAfterDamage)
                .put("wilAfterRestore", wilAfterRestore)
                .put("agiDuring", agiDuring)
                .put("agiAfterFirstExpiry", agiAfterFirstExpiry)
                .put("agiAfter", agiAfter)
                .put("destrDuring", destrDuring)
                .put("destrAfterFortifyExpiry", destrAfterFortifyExpiry)
                .put("destrAfterRestore", destrAfterRestore)
                .put("convDamage", (double) stats.attributes[4].getDamage())
                .put("convModified", (double) stats.modifiedAttribute(4))
                .put("aggPair", aggPair);
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW spell resistance ports
     * (spellresistance.cpp, loadmgef.cpp:288-347/365-420 @ f4bec41):
     * full table entry counts, spot mappings, a fractional-roll percent
     * at Willpower 40 Luck 40 (x 44 scaled by 50/100 = 22, roll 10.5),
     * and the null-spell uncapped default.
     */
    private static final class MagicResistanceCommand implements Command {
        @Override
        public String name() {
            return "magic.resistance";
        }

        @Override
        public String description() {
            return "OpenMW spell resistance samples (table coverage, float roll, null-spell default)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            int resistEntries = 0;
            int weaknessEntries = 0;
            for (int i = 0; i < MagicRules.EFFECT_COUNT; i++) {
                if (MagicRules.resistEffectFor(i) >= 0) {
                    resistEntries++;
                }
                if (MagicRules.weaknessEffectFor(i) >= 0) {
                    weaknessEntries++;
                }
            }
            Json.Obj data = Json.obj()
                .put("resistEntries", resistEntries)
                .put("weaknessEntries", weaknessEntries)
                .put("burdenResist", MagicRules.resistEffectFor(MagicRules.EFFECT_BURDEN))
                .put("paralyzeResist", MagicRules.resistEffectFor(MagicRules.EFFECT_PARALYZE))
                .put("paralyzeWeakness", MagicRules.weaknessEffectFor(MagicRules.EFFECT_PARALYZE))
                .put("disintegrateResist", MagicRules.resistEffectFor(MagicRules.EFFECT_DISINTEGRATE_WEAPON))
                .put("vampirismResist", MagicRules.resistEffectFor(MagicRules.EFFECT_VAMPIRISM))
                .put("corprusWeakness", MagicRules.weaknessEffectFor(MagicRules.EFFECT_CORPRUS))
                .put("floatRollPercent", MagicRules.resistancePercent(
                    MagicRules.EFFECT_FIRE_DAMAGE, 0, false, 40, 40, 1.0, 100, 10.5))
                .put("nullSpellUncapped", MagicRules.uncappedCastChance(
                    null, null, null, 0, 0, 1.0, 0, 0, 0, false, true));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW per-actor spell list
     * (spells.cpp @ f4bec41): synthetic purge counts by spell type and
     * the 24-hour power boundary at use time 100 (blocked at 123.9,
     * ready at 124).
     */
    private static final class MagicSpellsCommand implements Command {
        private static EsmSpell sampleSpell(String id, int type, int... effectIds) {
            EsmSpell spell = new EsmSpell();
            spell.id = id;
            spell.type = type;
            for (int effectId : effectIds) {
                spell.effects.add(new EsmEffect(effectId, -1, -1, 0, 0, 0, 1, 1));
            }
            return spell;
        }

        @Override
        public String name() {
            return "magic.spells";
        }

        @Override
        public String description() {
            return "OpenMW per-actor spell list samples (purge counts, power cooldown)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            Map<String, EsmSpell> byId = Map.of(
                "common", sampleSpell("common", EsmSpell.TYPE_DISEASE),
                "blight", sampleSpell("blight", EsmSpell.TYPE_BLIGHT),
                "blightcorp", sampleSpell("blightcorp", EsmSpell.TYPE_BLIGHT, MagicRules.EFFECT_CORPRUS),
                "curse", sampleSpell("curse", EsmSpell.TYPE_CURSE),
                "fireball", sampleSpell("fireball", EsmSpell.TYPE_SPELL),
                "power", sampleSpell("power", EsmSpell.TYPE_POWER));
            io.github.jvmmw.actor.Spells spells = new io.github.jvmmw.actor.Spells();
            spells.addSpell("Fireball");
            boolean dedup = !spells.addSpell("fireball");
            spells.addSpell("common");
            spells.addSpell("blight");
            spells.addSpell("blightcorp");
            spells.addSpell("curse");
            spells.setSelectedSpell("fireball");
            int purgedCommon = spells.purgeCommonDisease(byId);
            int purgedBlight = spells.purgeBlightDisease(byId);
            int purgedCorprus = spells.purgeCorprusDisease(byId);
            int purgedCurses = spells.purgeCurses(byId);
            boolean selectedKept = "fireball".equals(spells.getSelectedSpell());
            spells.usePower("power", 100);
            Json.Obj data = Json.obj()
                .put("dedup", dedup)
                .put("purgedCommon", purgedCommon)
                .put("purgedBlight", purgedBlight)
                .put("purgedCorprus", purgedCorprus)
                .put("purgedCurses", purgedCurses)
                .put("selectedKept", selectedKept)
                .put("remaining", spells.getSpells().toString())
                .put("powerReady1239", spells.canUsePower("power", 123.9))
                .put("powerReady124", spells.canUsePower("power", 124));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW active-spell store
     * (activespells.cpp @ f4bec41): merge appends the missing line,
     * purge by caster removes the group, and worn constant effects
     * plus spell-store grants land one instance each.
     */
    private static final class MagicActiveCommand implements Command {
        private static EsmMagicEffect mgef(int index, int flags) {
            EsmMagicEffect mgef = new EsmMagicEffect();
            mgef.index = index;
            mgef.id = "E" + index;
            mgef.flags = flags;
            return mgef;
        }

        private static EsmEffect line(int effectId, int range, int duration, int magnMin, int magnMax) {
            return new EsmEffect(effectId, -1, -1, range, 0, duration, magnMin, magnMax);
        }

        @Override
        public String name() {
            return "magic.active";
        }

        @Override
        public String description() {
            return "OpenMW active-spell samples (merge, purge by caster, equipment and spell-store grants)";
        }

        @Override
        public CommandResult execute(List<String> args) {
            EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
            byIndex[14] = mgef(14, 0);
            byIndex[15] = mgef(15, 0);
            byIndex[16] = mgef(16, 0);
            byIndex[80] = mgef(80, 0);
            MagicRules.Caster caster = new MagicRules.Caster(40, 40, 1.0, 100);
            MagicRules.Target self = new MagicRules.Target(40, 40, 1.0, 100, true);
            List<EffectInstance> list = new ArrayList<>();
            EffectInstances.Ctx ctx = new EffectInstances.Ctx("caster a", "", true);
            EffectInstances.applyLinesEx(list,
                List.of(line(14, 0, 10, 5, 5), line(15, 0, 10, 5, 5)), byIndex,
                "spell x", caster, self, new int[]{0, 0}, new float[]{0f, 0f}, ctx);
            int afterFirst = list.size();
            EffectInstances.applyLinesEx(list,
                List.of(line(16, 0, 10, 5, 5)), byIndex,
                "spell x", caster, self, new int[]{0}, new float[]{0f}, ctx);
            int afterMerge = list.size();
            int purged = EffectInstances.purgeByCaster(list, "caster a", null);
            EffectInstances.refreshEquipment(list, null, "player",
                Map.of("boots x", List.of(line(80, 0, 0, 10, 10))), byIndex, null);
            EsmSpell ability = new EsmSpell();
            ability.id = "test ability";
            ability.type = EsmSpell.TYPE_ABILITY;
            ability.effects.add(line(14, 0, 10, 5, 5));
            EffectInstances.refreshSpellStore(list, null, "player",
                Map.of("test ability", ability), byIndex, null);
            int equipment = 0;
            int spellStore = 0;
            for (EffectInstance instance : list) {
                if (instance.equipment) {
                    equipment++;
                }
                if (instance.spellStore) {
                    spellStore++;
                }
            }
            Json.Obj data = Json.obj()
                .put("afterFirst", afterFirst)
                .put("afterMerge", afterMerge)
                .put("purgedByCaster", purged)
                .put("equipmentCount", equipment)
                .put("spellStoreCount", spellStore)
                .put("total", list.size());
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW skill progression ports
     * (skillhandlers.lua, playerskillhandlers.lua, npcstats.cpp
     * @ f4bec41): requirements at base 9, weapon uses at gain 6.25
     * (exactly half the misc requirement per use) raising LongBlade
     * 9 to 10 under misc and major flags, then a level-up at 10
     * progress with Endurance base 40.
     */
    private static final class SkillProgressionCommand implements Command {
        @Override
        public String name() {
            return "skill.progression";
        }

        @Override
        public String description() {
            return "OpenMW skill progression requirement, gain, counter, and level-up samples";
        }

        @Override
        public CommandResult execute(List<String> args) {
            EsmSkill longBlade = new EsmSkill();
            longBlade.index = 5;
            longBlade.attribute = 0;
            longBlade.specialization = 0;
            longBlade.useValue[0] = 6.25f;
            PlayerStats stats = PlayerStats.person();
            stats.setSkill(5, 9);
            Json.Obj data = Json.obj()
                .put("reqMiscAt9", (double) SkillRules.progressRequirement(9, false, false, false))
                .put("reqMinorAt9", (double) SkillRules.progressRequirement(9, false, true, false))
                .put("reqMajorAt9", (double) SkillRules.progressRequirement(9, true, false, false))
                .put("reqMajorSpecAt9", (double) SkillRules.progressRequirement(9, true, false, true))
                .put("multFor0", SkillRules.levelUpAttributeMultiplier(0))
                .put("multFor1", SkillRules.levelUpAttributeMultiplier(1))
                .put("multFor5", SkillRules.levelUpAttributeMultiplier(5))
                .put("multFor10", SkillRules.levelUpAttributeMultiplier(10));
            boolean rose = stats.skillUsed(5, longBlade, 0, 1f, false, false, false);
            data.put("roseAfter1Use", rose)
                .put("progressAfter1Use", (double) stats.stats().skills[5].getProgress())
                .put("longBladeAfter1Use", stats.skill(5));
            rose = stats.skillUsed(5, longBlade, 0, 1f, false, false, false);
            data.put("roseAfter2Uses", rose)
                .put("longBladeAfter2Uses", stats.skill(5))
                .put("progressAfterLevelUp", (double) stats.stats().skills[5].getProgress())
                .put("levelProgressAfterMisc", stats.levelProgress())
                .put("strIncreasesAfterMisc", stats.skillIncreasesForAttribute(0))
                .put("specIncreasesAfterMisc", stats.skillIncreasesForSpecialization(0));
            stats.setSkill(5, 9);
            stats.stats().skills[5].setProgress(0);
            for (int i = 0; i < 2; i++) {
                stats.skillUsed(5, longBlade, 0, 1f, true, false, false);
            }
            data.put("levelProgressAfterMajor", stats.levelProgress());
            stats.setLevelProgress(10);
            ActorVitals vitals = ActorVitals.person();
            stats.levelUp(vitals);
            data.put("levelAfterLevelUp", stats.level())
                .put("levelProgressAfterLevelUp", stats.levelProgress())
                .put("baseHealthAfterLevelUp", (double) vitals.baseHealth)
                .put("healthAfterLevelUp", (double) vitals.health)
                .put("strIncreasesAfterLevelUp", stats.skillIncreasesForAttribute(0))
                .put("specIncreasesAfterLevelUp", stats.skillIncreasesForSpecialization(0));
            return CommandResult.ok(data);
        }
    }

    /**
     * Parity dump for the OpenMW hit-contact ports (combat.cpp
     * getDistanceToBounds, isInMeleeReach, getHitContact arc and vertical
     * checks, getAggroDistance, getMeleeWeaponReach @ f4bec41): boundary
     * samples around the 128 reach and the 60 over 90 sine tolerances.
     */
    private static final class CombatContactCommand implements Command {
        @Override
        public String name() {
            return "combat.contact";
        }

        @Override
        public String description() {
            return "OpenMW hit-contact distance, arc, vertical, and reach samples";
        }

        @Override
        public CommandResult execute(List<String> args) {
            double rad40 = Math.toRadians(40);
            double rad45 = Math.toRadians(45);
            Json.Obj data = Json.obj()
                .put("boundsDist200", (double) CombatRules.distanceToBounds(200f, 30f, 40f))
                .put("boundsDist190", (double) CombatRules.distanceToBounds(190f, 30f, 40f))
                .put("reach120In", CombatRules.isInMeleeReach(0f, 120f, 128f))
                .put("reachAtLimitOut", CombatRules.isInMeleeReach(0f, 128f, 128f))
                .put("heightAtLimitOut", CombatRules.isInMeleeReach(128f, 0f, 128f))
                .put("arc40In", CombatRules.inHitArc(0, 1, Math.sin(rad40), Math.cos(rad40)))
                .put("arc45Out", CombatRules.inHitArc(0, 1, Math.sin(rad45), Math.cos(rad45)))
                .put("arcBoundaryIn", CombatRules.inHitArc(0, 1, 2, Math.sqrt(5)))
                .put("arcBehindOut", CombatRules.inHitArc(0, 1, 0, -1))
                .put("verticalBelowOk", CombatRules.verticalAngleOk(0f, -0.5f, 0.1f))
                .put("verticalAboveSkip", CombatRules.verticalAngleOk(0f, 0.8f, 0.9f))
                .put("aggroXY", (double) CombatRules.aggroDistance(3f, 4f, 10f, true))
                .put("aggro3D", (double) CombatRules.aggroDistance(3f, 4f, 10f, false))
                .put("fightBias4000", (double) CombatRules.fightDistanceBias(4000f))
                .put("h2hNpcReach", CombatRules.meleeReach(false, 0, true))
                .put("h2hCreatureReach", CombatRules.meleeReach(false, 0, false));
            return CommandResult.ok(data);
        }
    }

    private static CombatRules.Fighter sampleFighter(int skill, int agility, int luck) {
        CombatRules.Fighter f = new CombatRules.Fighter();
        f.skill = skill;
        f.agility = agility;
        f.luck = luck;
        f.fatigueTerm = 1.25;
        f.fatigueCurrent = 100f;
        f.fatigueMax = 100f;
        return f;
    }

    private static CombatRules.WeaponRatingContext sampleRateCtx(CombatRules.Fighter att,
                                                                 CombatRules.Fighter def) {
        CombatRules.WeaponRatingContext ctx = new CombatRules.WeaponRatingContext();
        ctx.attacker = att;
        ctx.defender = def;
        ctx.strength = 50;
        ctx.actorIsNpc = true;
        ctx.enemyMaxAttackDistance = 128f;
        return ctx;
    }

    private static io.github.jvmmw.esm.EsmObject conditionSword() {
        io.github.jvmmw.esm.EsmObject sword = new io.github.jvmmw.esm.EsmObject();
        sword.rec = "WEAP";
        sword.weaponType = 1;
        sword.chopMin = 10;
        sword.chopMax = 10;
        sword.weaponHealth = 100;
        return sword;
    }

    private static io.github.jvmmw.esm.ItemInstance conditionInstance(int charge) {
        io.github.jvmmw.esm.ItemInstance inst =
            new io.github.jvmmw.esm.ItemInstance("sample sword", conditionSword());
        inst.charge = charge;
        return inst;
    }

    /** Charge ladder: 77 at cost 16 spends four times, leaving 13. */
    private static float chargeLadderLeft() {
        io.github.jvmmw.esm.EsmEnchantment enchantment = new io.github.jvmmw.esm.EsmEnchantment();
        enchantment.cost = 20;
        enchantment.charge = 77;
        enchantment.type = io.github.jvmmw.esm.EsmEnchantment.WHEN_USED;
        io.github.jvmmw.esm.ItemInstance inst = new io.github.jvmmw.esm.ItemInstance("sample", null);
        inst.enchantCharge = 77f;
        for (int i = 0; i < 4; i++) {
            MagicRules.spendEnchantmentCharge(inst, enchantment, new io.github.jvmmw.esm.EsmMagicEffect[0],
                16, false, false);
        }
        return inst.enchantCharge;
    }

    /** The fifth ladder cast at cost 16 from 13 refuses and keeps 13. */
    private static float chargeRefusedLeft() {
        io.github.jvmmw.esm.EsmEnchantment enchantment = new io.github.jvmmw.esm.EsmEnchantment();
        enchantment.cost = 20;
        enchantment.charge = 77;
        enchantment.type = io.github.jvmmw.esm.EsmEnchantment.WHEN_USED;
        io.github.jvmmw.esm.ItemInstance inst = new io.github.jvmmw.esm.ItemInstance("sample", null);
        inst.enchantCharge = 13f;
        MagicRules.spendEnchantmentCharge(inst, enchantment, new io.github.jvmmw.esm.EsmMagicEffect[0],
            16, false, false);
        return inst.enchantCharge;
    }

    /** Awareness at distance 10, vanilla GMSTs: frontal target 33.5, behind 61.0. */
    private static boolean awarenessSample(int roll, float dirX) {
        return CombatRules.awarenessCheck(false, true,
            true, 100, 50, 50, 1.25, 0, 0, true, true, 0,
            10, 40, 40, 0, 1.25,
            10f, 0f, 0f, 0f, 0f, 0f, true, dirX, 0f, 0f, roll);
    }

    /** Reaction ticks to fire: 0.25 decrements, then the fire tick (aicombat.cpp:679-682). */
    private static int reactionTicks(float cooldownSeconds) {
        float left = cooldownSeconds;
        int ticks = 0;
        while (true) {
            ticks++;
            if (left <= 0f) {
                return ticks;
            }
            left -= CombatRules.AI_REACTION_TIME;
        }
    }

    private static float rateWeaponSample() {
        io.github.jvmmw.esm.EsmObject blade = new io.github.jvmmw.esm.EsmObject();
        blade.rec = "WEAP";
        blade.weaponType = 1;
        blade.chopMin = 5;
        blade.chopMax = 15;
        blade.slashMin = 5;
        blade.slashMax = 20;
        blade.thrustMin = 5;
        blade.thrustMax = 10;
        blade.weaponSpeed = 1.0f;
        blade.weaponHealth = 100;
        CombatRules.WeaponRatingInput in = new CombatRules.WeaponRatingInput();
        in.weapon = blade;
        in.itemHealth = 100;
        in.equipmentSkill = 80;
        return CombatRules.rateWeapon(
            sampleRateCtx(sampleFighter(80, 50, 40), sampleFighter(50, 40, 40)), in, -1, 0f, 0f);
    }

    private static float rateBowSample(boolean withArrows) {
        io.github.jvmmw.esm.EsmObject bow = new io.github.jvmmw.esm.EsmObject();
        bow.rec = "WEAP";
        bow.weaponType = 9;
        bow.chopMin = 8;
        bow.chopMax = 12;
        bow.weaponSpeed = 1.0f;
        bow.weaponHealth = 100;
        CombatRules.WeaponRatingInput in = new CombatRules.WeaponRatingInput();
        in.weapon = bow;
        in.itemHealth = 100;
        in.equipmentSkill = 60;
        CombatRules.WeaponRatingContext ctx =
            sampleRateCtx(sampleFighter(60, 50, 40), sampleFighter(50, 40, 40));
        ctx.distMinusHalfExtents = 5000f;
        return CombatRules.rateWeapon(ctx, in, -1, withArrows ? 15f : 0f, 0f);
    }

    /**
     * Parity dump for the OpenMW movement ports (npc.cpp and
     * creature.cpp speed and jump formulas, class.cpp encumbrance
     * @ f4bec41): vanilla GMSTs and sample speeds at Speed 40.
     */
    private static final class MovementSpeedsCommand implements Command {
        @Override
        public String name() {
            return "movement.speeds";
        }

        @Override
        public String description() {
            return "OpenMW walk, run, swim, fly, creature, and jump samples at vanilla GMSTs";
        }

        @Override
        public CommandResult execute(List<String> args) {
            MovementRules.Gmsts g = MovementRules.Gmsts.VANILLA;
            Json.Obj data = Json.obj()
                .put("fMinWalkSpeed", (double) g.minWalkSpeed())
                .put("fMaxWalkSpeed", (double) g.maxWalkSpeed())
                .put("fWereWolfRunMult", (double) g.werewolfRunMult())
                .put("walkSpeed40", (double) MovementRules.npcWalkSpeed(g, 40, 0f, false))
                .put("walkSpeed40Sneak", (double) MovementRules.npcWalkSpeed(g, 40, 0f, true))
                .put("runSpeed40Athletics10", (double) MovementRules.npcMaxSpeed(g, 40, 10, 0f, false, true, false, 0, 0, false, false, false, false, false))
                .put("swimSpeed40Athletics10", (double) MovementRules.npcMaxSpeed(g, 40, 10, 0f, false, false, true, 0, 0, false, false, false, false, false))
                .put("swimSneakRunSpeed40Athletics10", (double) MovementRules.npcMaxSpeed(g, 40, 10, 0f, true, true, true, 0, 0, false, false, false, false, false))
                .put("werewolfRunSpeed40Athletics10", (double) MovementRules.npcMaxSpeed(g, 40, 10, 0f, false, true, false, 0, 0, false, false, false, true, true))
                .put("flySpeed40Levitate60", (double) MovementRules.npcMaxSpeed(g, 40, 10, 0f, false, false, false, 60, 0, false, false, false, false, false))
                .put("creatureWalk40", (double) MovementRules.creatureWalkSpeed(g, 40))
                .put("creatureFlyFlag40", (double) MovementRules.creatureMaxSpeed(g, 40, 0, 0f, true, false, 0, 0, false, false, false, false))
                .put("jumpAcrobatics5", (double) MovementRules.npcJump(g, 5, 0, 0f, 1.25, false, false, false, false))
                .put("jumpFatigueLoss", (double) MovementRules.jumpFatigueLoss(g, 0f))
                .put("capacityStrength40", (double) MovementRules.capacity(g, 40))
                .put("normalizedEnc100of200", (double) MovementRules.normalizedEncumbrance(100, 200))
                .put("encFeatherBurden", (double) MovementRules.encumbrance(100, 30, 10))
                .put("encFloorZero", (double) MovementRules.encumbrance(100, 150, 0))
                .put("overCapacitySpeed", (double) MovementRules.npcMaxSpeed(g, 40, 0,
                    MovementRules.normalizedEncumbrance(250, MovementRules.capacity(g, 40)),
                    false, false, false, 0, 0, false, false, false, false, false))
                .put("gravity", (double) MovementRules.GRAVITY)
                .put("fallDamageMin", (double) g.fallDamageDistanceMin())
                .put("fall1000Acro40", (double) MovementRules.fallDamage(g, 1000f, 40, 0f))
                .put("fall1000Acro0", (double) MovementRules.fallDamage(g, 1000f, 0, 0f))
                .put("fall399Acro40", (double) MovementRules.fallDamage(g, 399f, 40, 0f));
            return CommandResult.ok(data);
        }
    }
}
