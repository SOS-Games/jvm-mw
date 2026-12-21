package io.github.jvmmw.debug;

import io.github.jvmmw.esm.AiPackage;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EquipRules;
import io.github.jvmmw.esm.EsmCreature;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmLevc;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.esm.EsmNpc;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmPathgrid;
import io.github.jvmmw.esm.EsmReader;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.esm.LevelledCreatures;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.render.CellLighting;
import io.github.jvmmw.render.LandMesh;
import io.github.jvmmw.render.NavmeshCache;
import io.github.jvmmw.render.NavmeshDb;
import io.github.jvmmw.render.NavmeshQuery;
import io.github.jvmmw.render.NpcMannequin;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;
import io.github.sosgames.engine.console.CommandRegistry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Text dumps of the same ESM/NIF parsers the viewer uses, with no window.
 * From the repo root: gradlew.bat :core:debugCli --args="help"
 *
 * nif — a door or wall that looks offset. cell / spawn — fog and where you
 * arrive. exterior — the 21-cell walk grid. npc / crea / actor / levc / spell / kf —
 * how a person or creature is put together, including their AI package list.
 * pgrd — that
 * cell’s walk-graph nodes. collision — NIF triangles near a standing
 * capsule. probe — walk the capsule eight ways from a spot and flag blocked walks.
 * navdb — OpenMW navmesh.db tiles vs cell edges
 * and which Recast tiles would patch. navpath — Detour corners from spawn
 * to a point east of it. engine — JSON from the engine console (help,
 * engine.info, debug.vars, gl.timers, profile.sections) with no window.
 */
public final class DebugCli {
    private DebugCli() {
    }

    public static void main(String[] args) throws Exception {
        AiPackage.checkFinishFront();
        AiPackage.checkWanderHours();
        AiPackage.checkTravelRange();
        AiPackage.checkFollow();
        AiPackage.checkEscort();
        if (args.length == 0 || "help".equalsIgnoreCase(args[0]) || "-h".equals(args[0])) {
            System.out.print(help());
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "nif" -> nif(require(args, 1, "nif <vfs-or-path>"));
            case "cell" -> cell(require(args, 1, "cell <interior name>"));
            case "interiors" -> interiors(args.length > 1 ? args[1] : "");
            case "spawn" -> spawn(require(args, 1, "spawn <interior name>"));
            case "npc" -> npc(require(args, 1, "npc <id>"));
            case "gear" -> gear(args);
            case "crea" -> crea(require(args, 1, "crea <id>"));
            case "actor" -> actor(require(args, 1, "actor <id>"));
            case "levc" -> levc(require(args, 1, "levc <id>"));
            case "spell" -> spell(require(args, 1, "spell <id>[,<id>...]"));
            case "kf" -> kf(require(args, 1, "kf <vfs-or-path> [key-filter]"));
            case "exterior" -> exterior(require(args, 1, "exterior <gridX> <gridY>"));
            case "pgrd" -> pgrd(require(args, 1, "pgrd <interior name> | <gridX> <gridY>"));
            case "collision", "col" -> CollisionDump.run(require(args, 1,
                "collision <interior name> <x> <y> <z> [radius] | <gridX> <gridY> <x> <y> <z> [radius]"));
            case "probe" -> WalkProbe.run(require(args, 1,
                "probe <gridX> <gridY> <tesX> <tesY> <feetZ> [seconds] [unitsPerSecond]"));
            case "navdb" -> NavmeshDbDump.run(args.length > 1 ? require(args, 1, "navdb") : "");
            case "navpath" -> navpath(args.length > 1 ? require(args, 1, "navpath") : "-2 -9");
            case "engine" -> engine(args);
            default -> {
                System.err.println("Unknown command: " + args[0]);
                System.out.print(help());
                System.exit(2);
            }
        }
    }

    public static String help() {
        return """
            JVM-MW debug CLI (no window). Cwd must be the repo root so local.properties resolves.

            gradlew.bat :core:debugCli --args="help"
            gradlew.bat :core:debugCli --args="nif meshes/d/door_cavern_doors00.nif"
            gradlew.bat :core:debugCli --args="cell Addamasartus"
            gradlew.bat :core:debugCli --args="interiors cave"
            gradlew.bat :core:debugCli --args="spawn Addamasartus"
            gradlew.bat :core:debugCli --args="npc sellus gravius"
            gradlew.bat :core:debugCli --args="gear npc guard"
            gradlew.bat :core:debugCli --args="crea nix-hound"
            gradlew.bat :core:debugCli --args="actor fargoth"
            gradlew.bat :core:debugCli --args="levc ex_bittercoast_lev+0"
            gradlew.bat :core:debugCli --args="spell fire bite,flame,hearth heal"
            gradlew.bat :core:debugCli --args="kf meshes/xbase_anim.kf"
            gradlew.bat :core:debugCli --args="exterior -2 -9"
            gradlew.bat :core:debugCli --args="pgrd -2 -9"
            gradlew.bat :core:debugCli --args="collision Addamasartus 499 1822 140"
            gradlew.bat :core:debugCli --args="probe -4 -7 -32768 -49203 721"
            gradlew.bat :core:debugCli --args="navdb -2 -9"
            gradlew.bat :core:debugCli --args="navpath -2 -9"
            gradlew.bat :core:debugCli --args="engine help"
            gradlew.bat :core:debugCli --args="engine engine.info"
            gradlew.bat :core:debugCli --args="engine debug.vars"
            gradlew.bat :core:debugCli --args="engine gl.timers"
            gradlew.bat :core:debugCli --args="engine profile.sections"
            gradlew.bat :core:debugCli --args="engine groundcover.stats"

            nif        Node tree + local transforms. VFS path extracts from BSA into testdata/.
            cell       One interior: fog, spawn, doors, NPCs. Kit STAT lines include world AABB.
                       Then seam meet/gap/islands: whether cave hull triangles actually touch.
                       Header includes pgrd=N e=M.
            interiors  All interiors: span / fog / spawn. Optional substring filter. CELL-only pass.
            spawn      Inbound DODT for an interior (the OpenMW arrival point).
            npc        One NPC_: race, head, hair, skeleton, equipped CLOT/ARMO parts, wander= and allowed= pathgrid dests, then active= and the AI package list.
            crea       One CREA: model, corrected x-path, flags, scale, wander= and allowed=, then active= and the AI package list.
            actor      NPC_ or CREA by id or name. NPC wins if both match. Same text as npc or crea, including packages.
            levc       One creature leveled list: flags, chance-none, level/id rows.
            spell      SPEL by id (comma-separated ids batch in one run): name, type, stored cost, flags, autocalc and computed cost, then one line per effect.
            kf         Text-key groups and bone tracks from a Morrowind .kf (BSA or extra data dirs).
            exterior   5x5 minus corners around a grid: 21 grid= lines, then center spawn/doors.
                       crea= hardcoded, levc=/levcNone= a dry roll at player level 1. Each grid= has pgrd=.
            pgrd       One cell's pathgrid nodes and edges. Interior name or exterior grid.
            collision  NIF triangles near a standing capsule (radius 30, height 128). d= is
                       clearance from the capsule surface; 0 means it touches. Interior name
                       then TES x y z, or an exterior grid then TES x y z. Optional radius
                       (default 80) is how far from the capsule to look. A swing door is
                       listed closed and open (+90 yaw). No Bullet. Land is a heightfield
                       and is not in the list. col is the same command.
            navdb      OpenMW navmesh.db Recast tiles vs TES cell edges. Default Town (-2,-9) 5x5.
                       Writes build/navdb-*.png (green tris, yellow cell grid, red missing tiles,
                       magenta uncovered edge samples). Then rebakes those Recast tiles from land
                       and writes build/navdb-*-after.png (cyan=rebaked, magenta=still uncovered).
            navpath    Detour polyline from inbound spawn 512 TES east. Interior name or exterior grid.
                       Prints db= tiles= path= and wp= TES corners. path=0 if the db is missing.
            engine     One JSON object from the engine console. help, engine.info, debug.vars,
                       gl.timers, profile.sections, groundcover.stats. No window, so gl.timers
                       and groundcover.stats are unbound until the viewer runs.

            Viewer: HUD Dump or F3 copies camera/fog/perf to the clipboard and writes build/debug-snapshot.txt.
            F4 toggles the fps overlay. Wait for overlay n=60 before treating fps as settled. Headless CLI has no fps.
            E activates the closest door, container, or takeable item (192 units). A closer NPC or creature logs their AI packages instead. Named interior dest loads that cell.
            Empty-DNAM dest loads a 5x5-minus-corners around that exterior grid. HUD Town loads exterior (-2, -9).
            """;
    }

    private static void engine(String[] args) {
        StringBuilder line = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            if (i > 1) {
                line.append(' ');
            }
            if (args[i] != null) {
                line.append(args[i]);
            }
        }
        CommandRegistry.Response response = EngineConsole.execute(line.toString());
        System.out.println(response.json());
        if (!response.ok()) {
            System.exit(1);
        }
    }

    private static void nif(String path) throws Exception {
        // Comma-separated paths dump in one run (batch probe rule).
        for (String one : path.split(",")) {
            one = one.trim();
            if (one.isEmpty()) {
                continue;
            }
            try {
                Path file = Path.of(one);
                if (!Files.isRegularFile(file)) {
                    file = TestData.ensureNif(one.replace('\\', '/'));
                }
                NifFile nif = NifFile.parse(Files.readAllBytes(file), file.toString());
                System.out.println(file);
                System.out.print(NifDump.dump(nif));
            } catch (Exception e) {
                System.out.println("FAILED " + one + ": " + e);
            }
        }
    }

    private static void kf(String arg) throws Exception {
        // Optional trailing key filter: kf <path> spellcast prints that group's text keys.
        String path = arg;
        String filter = null;
        int split = arg.lastIndexOf(' ');
        if (split > 0) {
            String head = arg.substring(0, split);
            Path headFile = Path.of(head);
            if (Files.isRegularFile(headFile) || TestData.vfsExists(head.replace('\\', '/'))) {
                path = head;
                filter = arg.substring(split + 1);
            }
        }
        Path file = Path.of(path);
        if (!Files.isRegularFile(file)) {
            file = TestData.ensureNif(path.replace('\\', '/'));
        }
        NifFile nif = NifFile.parse(Files.readAllBytes(file), file.toString());
        io.github.jvmmw.nif.KfFile kf = io.github.jvmmw.nif.KfFile.load(nif, file.toString());
        System.out.print(kf.describe());
        if (filter != null) {
            // Comma-separated filters match in one run (batch probe rule).
            String[] needles = filter.toLowerCase(Locale.ROOT).split(",");
            for (io.github.jvmmw.nif.KfFile.TextKey key : kf.textKeys) {
                String text = key.text.toLowerCase(Locale.ROOT);
                for (String needle : needles) {
                    if (text.contains(needle.trim())) {
                        System.out.println("  key t=" + key.time + " \"" + key.text + "\"");
                        break;
                    }
                }
            }
            // A filter naming a whole group also samples pelvis/spine poses
            // at start, mid, and stop: hit recoil vs knockdown fall shows
            // up as pelvis height (TES z).
            for (String needle : needles) {
                String group = needle.trim();
                io.github.jvmmw.nif.KfFile.IdleLoop loop = kf.play(group, "start", "stop", false);
                if (loop == null) {
                    continue;
                }
                float[] times = {loop.startTime, (loop.startTime + loop.stopTime) / 2f, loop.stopTime};
                for (io.github.jvmmw.nif.KfFile.BoneTrack track : kf.tracks.values()) {
                    String bone = track.bone.toLowerCase(Locale.ROOT);
                    if (!bone.equals("bip01") && !bone.contains("pelvis")) {
                        continue;
                    }
                    for (float t : times) {
                        com.badlogic.gdx.math.Quaternion q = new com.badlogic.gdx.math.Quaternion();
                        if (!track.data.rotations.empty()) {
                            track.data.rotations.interpQuat(t, q);
                        }
                        System.out.println("  pose " + group + " " + track.bone + " t=" + t
                            + " quat=(" + q.x + "," + q.y + "," + q.z + "," + q.w + ")");
                    }
                }
            }
        }
    }

    private static void exterior(String grid) throws Exception {
        String[] parts = grid.trim().split("[,\\s]+");
        if (parts.length < 2) {
            throw new IllegalArgumentException("Usage: exterior <gridX> <gridY>");
        }
        int gx = Integer.parseInt(parts[0]);
        int gy = Integer.parseInt(parts[1]);
        EsmFile.LoadedCell cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gx, gy);
        for (EsmFile.GridTile tile : cell.tiles) {
            System.out.println("grid= " + tile.gridX + " " + tile.gridY
                + " name=" + tile.name
                + " refs=" + tile.refs
                + " land=" + (int) tile.land.minHeight + ".." + (int) tile.land.maxHeight
                + " vtex=" + tile.land.uniqueVtex()
                + " layers=" + LandMesh.layerCount(tile.land, cell.lands, cell.landTextures)
                + " " + pgrdCounts(tile.pathgrid));
        }
        System.out.println("cell=" + cell.name
            + " grid=(" + cell.gridX + "," + cell.gridY + ")"
            + " interior=" + cell.interior
            + " refs=" + cell.refs.size()
            + " land=" + (int) cell.land.minHeight + ".." + (int) cell.land.maxHeight
            + " ltex=" + cell.landTextures.size()
            + " water=-1");
        if (cell.hasSpawn) {
            System.out.println("spawn census-exit tes=" + xyz(cell.spawnPos)
                + " heading=" + cell.spawnRot[2]);
        } else {
            System.out.println("spawn census-exit=<none>");
        }
        int doors = 0;
        int stat = 0;
        int npcs = 0;
        int crea = 0;
        int levc = 0;
        int levcNone = 0;
        Random rng = new Random();
        for (CellRef ref : cell.refs) {
            if (ref.deleted) {
                continue;
            }
            String key = ref.refId.toLowerCase(Locale.ROOT);
            if (cell.npcs.containsKey(key)) {
                npcs++;
                continue;
            }
            if (cell.creatures.containsKey(key)) {
                crea++;
                continue;
            }
            EsmLevc list = cell.levc.get(key);
            if (list != null) {
                String id = LevelledCreatures.pick(list, EsmLevc.PLAYER_LEVEL, rng, cell.levc, cell.creatures);
                if (id.isEmpty()) {
                    levcNone++;
                } else {
                    levc++;
                }
                continue;
            }
            EsmObject obj = cell.objects.get(key);
            if (obj == null) {
                continue;
            }
            if ("DOOR".equals(obj.rec)) {
                doors++;
                System.out.println("door " + ref.refId
                    + " tes=" + xyz(ref.pos)
                    + (ref.teleport ? " dest=" + ref.destCell + " dodt=" + xyz(ref.destPos) : " swing"));
            }
            if ("STAT".equals(obj.rec)) {
                stat++;
            }
        }
        System.out.println("doors=" + doors + " stat=" + stat + " npcs=" + npcs + " crea=" + crea
            + " levc=" + levc + " levcNone=" + levcNone);
    }

    private static void cell(String name) throws Exception {
        EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), name);
        float fogStart = fogStart(cell.fogDensity);
        System.out.println("cell=" + cell.name
            + " refs=" + cell.refs.size()
            + " fogDensity=" + cell.fogDensity
            + " fogStart=" + (int) fogStart
            + " fogEnd=" + (int) DebugVars.exteriorViewDistance
            + " " + pgrdCounts(cell.pathgrid));
        if (cell.hasSpawn) {
            System.out.println("spawn inbound tes=" + xyz(cell.spawnPos)
                + " heading=" + cell.spawnRot[2]);
        } else {
            System.out.println("spawn inbound=<none>");
        }
        System.out.println("fogColor=" + xyz(cell.fogColor));
        int doors = 0;
        int kit = 0;
        int npcs = 0;
        int crea = 0;
        int cont = 0;
        int take = 0;
        int books = 0;
        for (CellRef ref : cell.refs) {
            if (ref.deleted) {
                continue;
            }
            String key = ref.refId.toLowerCase(Locale.ROOT);
            EsmNpc npc = cell.npcs.get(key);
            if (npc != null) {
                npcs++;
                System.out.println("npc " + npc.id
                    + " tes=" + xyz(ref.pos)
                    + " yaw=" + ref.rot[2]
                    + " female=" + npc.female()
                    + " race=" + npc.race
                    + " head=" + npc.head
                    + " hair=" + npc.hair);
                continue;
            }
            EsmCreature creature = cell.creatures.get(key);
            if (creature != null) {
                crea++;
                System.out.println("crea " + creature.id
                    + " tes=" + xyz(ref.pos)
                    + " yaw=" + ref.rot[2]
                    + " scl=" + (ref.scale * creature.scale)
                    + " flags=0x" + Integer.toHexString(creature.flags)
                    + " modl=" + creature.model);
                continue;
            }
            EsmLevc list = cell.levc.get(key);
            if (list != null) {
                continue;
            }
            EsmObject obj = cell.objects.get(key);
            if (obj == null) {
                continue;
            }
            if ("CONT".equals(obj.rec)) {
                cont++;
                System.out.println("cont " + ref.refId
                    + " tes=" + xyz(ref.pos)
                    + " modl=" + obj.model
                    + " kf=" + containerKf(obj.model));
            }
            if (EsmObject.isTakeable(obj)) {
                take++;
                System.out.println("take " + ref.refId
                    + " tes=" + xyz(ref.pos)
                    + " modl=" + obj.model
                    + " rec=" + obj.rec);
            }
            if (EsmObject.isBook(obj)) {
                books++;
                System.out.println("book " + ref.refId
                    + " tes=" + xyz(ref.pos)
                    + " modl=" + obj.model);
            }
            if ("DOOR".equals(obj.rec)) {
                doors++;
                System.out.println("door " + ref.refId
                    + " tes=" + xyz(ref.pos)
                    + " rot=" + xyz(ref.rot)
                    + " scl=" + ref.scale
                    + " modl=" + obj.model
                    + (ref.teleport ? " dest=" + ref.destCell + " dodt=" + xyz(ref.destPos) : " swing"));
            }
            if (obj.model != null && obj.model.toLowerCase(java.util.Locale.ROOT).contains("in_c_plain")) {
                System.out.println("stat " + ref.refId + " rec=" + obj.rec
                    + " tes=" + xyz(ref.pos)
                    + " rot=" + xyz(ref.rot)
                    + " scl=" + ref.scale
                    + " " + obj.model);
            }
            if (KitSeams.isKitModel(obj.model)) {
                kit++;
                if (kit <= 40) {
                    System.out.println("kit " + obj.rec + " " + ref.refId
                        + " tes=" + xyz(ref.pos)
                        + " rot=" + xyz(ref.rot)
                        + " scl=" + ref.scale
                        + " " + obj.model
                        + " " + KitSeams.kitLine(ref, obj.model));
                }
            }
        }
        System.out.println("doors=" + doors + " kit=" + kit + " npcs=" + npcs + " crea=" + crea
            + " cont=" + cont + " take=" + take + " book=" + books);
        KitSeams.dump(cell);
    }

    private static void npc(String id) throws Exception {
        EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), TestData.CENSUS_CELL);
        EsmNpc npc = findNpc(cell, id);
        if (npc == null) {
            throw new IllegalStateException("No NPC_ matching " + id);
        }
        System.out.print(NpcMannequin.describe(npc, cell));
        System.out.print(AiPackage.format(npc.id, npc.name, npc.packages));
    }

    private static void actor(String id) throws Exception {
        EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), TestData.CENSUS_CELL);
        EsmNpc npc = findNpc(cell, id);
        if (npc != null) {
            System.out.print(NpcMannequin.describe(npc, cell));
            System.out.print(AiPackage.format(npc.id, npc.name, npc.packages));
            return;
        }
        EsmCreature crea = findCreature(cell, id);
        if (crea == null) {
            throw new IllegalStateException("No NPC_ or CREA matching " + id);
        }
        System.out.print(NpcMannequin.describeCreature(crea, cell));
        System.out.print(AiPackage.format(crea.id, crea.name, crea.packages));
    }

    private static void crea(String id) throws Exception {
        EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), TestData.PUNSABANIT);
        EsmCreature crea = findCreature(cell, id);
        if (crea == null) {
            throw new IllegalStateException("No CREA matching " + id);
        }
        System.out.print(NpcMannequin.describeCreature(crea, cell));
        System.out.print(AiPackage.format(crea.id, crea.name, crea.packages));
    }

    /**
     * Weapon inventory probe: gear npc &lt;substring&gt; scans every NPC_
     * template, gear &lt;gridX&gt; &lt;gridY&gt; / gear &lt;interior name&gt; scans
     * the NPCs placed in one cell. Leveled entries print as rolled
     * (seed 0, so the probe is repeatable); the pick line then mirrors
     * cacheNpcGear (first carried-right melee 0..8, first bow/crossbow,
     * first matching ammo) so a fists-in-combat report can be split
     * between "the record carries no weapon" and "the picker skipped it".
     */
    private static void gear(String[] args) throws Exception {
        if (args.length >= 2 && "npc".equalsIgnoreCase(args[1])) {
            String needle = joinTail(args, 2).toLowerCase(Locale.ROOT);
            if (needle.isEmpty()) {
                throw new IllegalArgumentException("Usage: gear npc <substring>");
            }
            EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), TestData.CENSUS_CELL);
            List<EsmNpc> matches = new ArrayList<>();
            for (EsmNpc npc : cell.npcs.values()) {
                if (npc.id.toLowerCase(Locale.ROOT).contains(needle)
                    || npc.name.toLowerCase(Locale.ROOT).contains(needle)) {
                    matches.add(npc);
                }
            }
            matches.sort(Comparator.comparing(n -> n.id.toLowerCase(Locale.ROOT)));
            for (EsmNpc npc : matches) {
                System.out.println("npc " + npc.id + " name=\"" + npc.name + "\"");
                printGear(cell, npc);
            }
            System.out.println("matched=" + matches.size());
            return;
        }
        EsmFile.LoadedCell cell;
        String[] grid = args.length >= 3 ? new String[]{args[1], args[2]} : new String[0];
        Integer gx = parseIntOrNull(grid.length == 2 ? grid[0] : null);
        Integer gy = parseIntOrNull(grid.length == 2 ? grid[1] : null);
        if (gx != null && gy != null) {
            cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gx, gy);
        } else {
            cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()),
                joinTail(args, 1));
        }
        System.out.println("cell=" + cell.name + " interior=" + cell.interior);
        int npcs = 0;
        for (CellRef ref : cell.refs) {
            if (ref.deleted) {
                continue;
            }
            if (gx != null && gy != null
                && (ref.pos[0] < gx * 8192f || ref.pos[0] >= (gx + 1) * 8192f
                || ref.pos[1] < gy * 8192f || ref.pos[1] >= (gy + 1) * 8192f)) {
                continue;
            }
            EsmNpc npc = cell.npcs.get(ref.refId.toLowerCase(Locale.ROOT));
            if (npc == null) {
                continue;
            }
            npcs++;
            System.out.println("npc " + npc.id + " name=\"" + npc.name + "\" tes=" + xyz(ref.pos));
            printGear(cell, npc);
        }
        System.out.println("npcs=" + npcs);
    }

    private static void printGear(EsmFile.LoadedCell cell, EsmNpc npc) {
        java.util.LinkedHashMap<String, Integer> counts = new java.util.LinkedHashMap<>();
        List<String> resolved = new ArrayList<>();
        Random rng = new Random(0);
        for (String itemId : npc.inventory) {
            if (itemId == null) {
                continue;
            }
            String key = itemId.toLowerCase(Locale.ROOT);
            if (counts.containsKey(key) && !cell.levi.containsKey(key)) {
                continue;
            }
            Integer orig = npc.inventoryCounts.get(key);
            int n = orig == null ? 1 : Math.max(0, orig);
            String concrete = key;
            if (cell.levi.containsKey(key)) {
                concrete = io.github.jvmmw.esm.EsmLevi.pick(cell.levi, cell.objects, key,
                    io.github.jvmmw.esm.EsmLevc.PLAYER_LEVEL, rng);
                System.out.println("  levi " + key + " -> " + (concrete == null ? "none" : concrete));
                if (concrete == null) {
                    counts.put(key, -1);
                    continue;
                }
            }
            resolved.add(concrete);
            counts.merge(concrete, n, Integer::sum);
        }
        EsmObject melee = null;
        EsmObject ranged = null;
        java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
        for (String key : resolved) {
            if (!seen.add(key)) {
                continue;
            }
            EsmObject obj = cell.objects.get(key);
            if (obj == null || !"WEAP".equals(obj.rec)) {
                continue;
            }
            Integer count = counts.get(key);
            System.out.println("  weap " + obj.id + " type=" + obj.weaponType
                + "(" + weaponTypeLabel(obj.weaponType) + ") count=" + (count == null ? 1 : count)
                + " slot=" + EquipRules.slotFor(obj));
            int slot = EquipRules.slotFor(obj);
            if (slot == EquipRules.SLOT_CARRIED_RIGHT && melee == null
                && obj.weaponType >= 0 && obj.weaponType <= 8) {
                melee = obj;
            }
            if (slot == EquipRules.SLOT_CARRIED_RIGHT && ranged == null
                && CombatRules.isRangedWeaponType(obj.weaponType)) {
                ranged = obj;
            }
        }
        String ammo = "none";
        if (ranged != null) {
            int need = CombatRules.ammoTypeFor(ranged.weaponType);
            for (String key : resolved) {
                EsmObject obj = cell.objects.get(key);
                if (obj == null || !"WEAP".equals(obj.rec) || obj.weaponType != need) {
                    continue;
                }
                Integer count = counts.get(key);
                ammo = obj.id + " x" + (count == null ? 1 : count);
                break;
            }
        }
        System.out.println("  pick melee=" + (melee == null ? "none" : melee.id)
            + " ranged=" + (ranged == null ? "none" : ranged.id)
            + " ammo=" + ammo);
    }

    private static String weaponTypeLabel(int type) {
        return switch (type) {
            case 0 -> "short blade 1h";
            case 1 -> "long blade 1h";
            case 2 -> "long blade 2h";
            case 3 -> "blunt 1h";
            case 4 -> "blunt 2h close";
            case 5 -> "blunt 2h wide";
            case 6 -> "spear";
            case 7 -> "axe 1h";
            case 8 -> "axe 2h";
            case 9 -> "bow";
            case 10 -> "crossbow";
            case 11 -> "thrown";
            case 12 -> "arrow";
            case 13 -> "bolt";
            default -> "?";
        };
    }

    private static Integer parseIntOrNull(String s) {
        if (s == null) {
            return null;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String joinTail(String[] args, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(args[i]);
        }
        return sb.toString().trim();
    }

    private static EsmNpc findNpc(EsmFile.LoadedCell cell, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        EsmNpc npc = cell.npcs.get(key);
        if (npc != null) {
            return npc;
        }
        for (EsmNpc candidate : cell.npcs.values()) {
            if (candidate.id.toLowerCase(Locale.ROOT).contains(key)
                || candidate.name.toLowerCase(Locale.ROOT).contains(key)) {
                return candidate;
            }
        }
        return null;
    }

    private static EsmCreature findCreature(EsmFile.LoadedCell cell, String id) {
        String key = id.toLowerCase(Locale.ROOT);
        EsmCreature crea = cell.creatures.get(key);
        if (crea != null) {
            return crea;
        }
        for (EsmCreature candidate : cell.creatures.values()) {
            if (candidate.id.toLowerCase(Locale.ROOT).contains(key)
                || candidate.name.toLowerCase(Locale.ROOT).contains(key)) {
                return candidate;
            }
        }
        return null;
    }

    private static void levc(String id) throws Exception {
        EsmFile.LoadedCell cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), TestData.CENSUS_CELL);
        String key = id.toLowerCase(Locale.ROOT);
        EsmLevc list = cell.levc.get(key);
        if (list == null) {
            for (EsmLevc candidate : cell.levc.values()) {
                if (candidate.id.toLowerCase(Locale.ROOT).contains(key)) {
                    list = candidate;
                    break;
                }
            }
        }
        if (list == null) {
            throw new IllegalStateException("No LEVC matching " + id);
        }
        System.out.println("levc " + list.id
            + " flags=0x" + Integer.toHexString(list.flags)
            + " allLevels=" + list.allLevels()
            + " chanceNone=" + list.chanceNone
            + " n=" + list.entries.size());
        for (EsmLevc.Entry e : list.entries) {
            System.out.println("  level=" + e.level + " " + e.id);
        }
    }

    /** One or more comma-separated spell ids in a single run (ids may contain spaces). */
    private static void spell(String ids) throws Exception {
        EsmFile file = EsmFile.load(EsmReader.open(TestData.esmPath()));
        for (String part : ids.split(",")) {
            String id = part.trim();
            if (!id.isEmpty()) {
                System.out.print(spellDump(file, id));
            }
        }
    }

    /** One spell's header and effect lines as text. Unknown ids print one not-found line. */
    public static String spellDump(EsmFile file, String id) {
        String key = id == null ? "" : id.toLowerCase(Locale.ROOT);
        EsmSpell spell = file == null ? null : file.spells.get(key);
        if (spell == null) {
            return "spell not found: " + id + "\n";
        }
        StringBuilder out = new StringBuilder();
        out.append("spell ").append(spell.id)
            .append(" name=\"").append(spell.name).append('"')
            .append(" type=").append(spell.type)
            .append(" cost=").append(spell.storedCost)
            .append(" flags=").append(spell.flags)
            .append(" autocalc=").append(spell.autocalc() ? 1 : 0)
            .append(" computed=").append(spell.autocalc()
                ? Integer.toString(MagicRules.spellCost(spell, file.magicEffectsByIndex)) : "-")
            .append('\n');
        for (int i = 0; i < spell.effects.size(); i++) {
            EsmEffect line = spell.effects.get(i);
            EsmMagicEffect mgef = MagicRules.mgefAt(file.magicEffectsByIndex, line.effectId);
            String name = "?";
            if (mgef != null) {
                name = mgef.id != null && !mgef.id.isEmpty() ? mgef.id : "?";
                String canonical = MagicRules.effectName(line.effectId);
                if ("?".equals(name) && canonical != null) {
                    name = canonical;
                }
            }
            out.append("  ").append(i)
                .append(" effect=").append(line.effectId).append(' ').append(name)
                .append(" school=").append(mgef == null ? "?" : MagicRules.schoolName(mgef.school))
                .append(" base=").append(mgef == null ? "?" : Float.toString(mgef.baseCost))
                .append(" speed=").append(mgef == null ? "?" : Float.toString(mgef.speed))
                .append(" range=").append(MagicRules.rangeName(line.range))
                .append(" area=").append(line.area)
                .append(" duration=").append(line.duration)
                .append(" magn=").append(line.magnMin).append('-').append(line.magnMax)
                .append(" icon=").append(mgef == null ? "?" : mgef.icon)
                .append('\n');
        }
        return out.toString();
    }

    private static void interiors(String filter) throws Exception {
        String needle = filter.toLowerCase(Locale.ROOT);
        List<EsmFile.InteriorSummary> all = EsmFile.listInteriors(EsmReader.open(TestData.esmPath()));
        List<EsmFile.InteriorSummary> hits = new ArrayList<>();
        for (EsmFile.InteriorSummary s : all) {
            if (needle.isEmpty() || s.name.toLowerCase(Locale.ROOT).contains(needle)) {
                hits.add(s);
            }
        }
        hits.sort(Comparator.comparing((EsmFile.InteriorSummary s) -> s.span).reversed());
        System.out.println("interiors=" + hits.size() + (needle.isEmpty() ? "" : " filter=" + filter)
            + " fogStart=7168*(1-density)");
        int n = 0;
        for (EsmFile.InteriorSummary s : hits) {
            if (n++ == 40) {
                System.out.println("... truncated, " + (hits.size() - 40) + " more");
                break;
            }
            float fogStart = fogStart(s.fogDensity);
            System.out.println(String.format(Locale.ROOT,
                "span=%6.0f fogD=%.2f fogStart=%5.0f refs=%4d spawn=%s  %s",
                s.span, s.fogDensity, fogStart, s.refs,
                s.hasSpawn ? xyz(s.spawnPos) : "-", s.name));
        }
    }

    private static void spawn(String name) throws Exception {
        List<EsmFile.InteriorSummary> all = EsmFile.listInteriors(EsmReader.open(TestData.esmPath()));
        EsmFile.InteriorSummary hit = null;
        for (EsmFile.InteriorSummary s : all) {
            if (s.name.equalsIgnoreCase(name)) {
                hit = s;
                break;
            }
        }
        if (hit == null) {
            throw new IllegalStateException("No interior named " + name);
        }
        if (!hit.hasSpawn) {
            System.out.println("cell=" + hit.name + " spawn inbound=<none>");
            return;
        }
        System.out.println("cell=" + hit.name
            + " spawn inbound tes=" + xyz(hit.spawnPos)
            + " rot=" + xyz(hit.spawnRot));
    }

    private static void pgrd(String spec) throws Exception {
        String[] parts = spec.trim().split("[,\\s]+");
        EsmFile.LoadedCell cell;
        EsmPathgrid grid;
        if (parts.length >= 2 && isInt(parts[0]) && isInt(parts[1])) {
            int gx = Integer.parseInt(parts[0]);
            int gy = Integer.parseInt(parts[1]);
            cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gx, gy);
            grid = EsmPathgrid.NONE;
            for (EsmFile.GridTile tile : cell.tiles) {
                if (tile.gridX == gx && tile.gridY == gy) {
                    grid = tile.pathgrid;
                    break;
                }
            }
        } else {
            cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), spec);
            grid = cell.pathgrid;
        }
        System.out.println("cell=" + cell.name
            + " grid=(" + grid.gridX + "," + grid.gridY + ")"
            + " interior=" + cell.interior
            + " " + pgrdCounts(grid));
        for (int i = 0; i < grid.points.size(); i++) {
            EsmPathgrid.Point p = grid.points.get(i);
            System.out.println("node=" + i + " tes=" + p.x + " " + p.y + " " + p.z
                + " conn=" + p.connections);
        }
        for (EsmPathgrid.Edge e : grid.edges) {
            System.out.println("edge=" + e.v0 + " " + e.v1);
        }
    }

    private static void navpath(String spec) throws Exception {
        Path db = NavmeshDb.dbFile();
        System.out.println("db=" + db.toAbsolutePath());
        String[] parts = spec == null ? new String[0] : spec.trim().split("[,\\s]+");
        if (parts.length == 1 && parts[0].isEmpty()) {
            parts = new String[0];
        }
        EsmFile.LoadedCell cell;
        NavmeshDb.Query q;
        if (parts.length >= 2 && isInt(parts[0]) && isInt(parts[1])) {
            int gx = Integer.parseInt(parts[0]);
            int gy = Integer.parseInt(parts[1]);
            cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), gx, gy);
            int r = EsmFile.CELL_GRID_RADIUS;
            q = NavmeshDb.queryExterior(gx - r, gy - r, gx + r, gy + r);
        } else if (parts.length >= 1) {
            cell = EsmFile.loadInterior(EsmReader.open(TestData.esmPath()), String.join(" ", parts));
            q = NavmeshDb.queryInterior(cell.name.toLowerCase(Locale.ROOT));
        } else {
            cell = EsmFile.loadExterior(EsmReader.open(TestData.esmPath()), TestData.TOWN_GRID_X, TestData.TOWN_GRID_Y);
            int r = EsmFile.CELL_GRID_RADIUS;
            q = NavmeshDb.queryExterior(TestData.TOWN_GRID_X - r, TestData.TOWN_GRID_Y - r,
                TestData.TOWN_GRID_X + r, TestData.TOWN_GRID_Y + r);
        }
        System.out.println("tiles=" + q.tiles.size());
        if (q.tiles.isEmpty()) {
            System.out.println("path=0");
            return;
        }
        for (NavmeshCache.Tile tile : q.tiles) {
            NavmeshQuery.addTile(q.world, tile);
        }
        float[] start = cell.hasSpawn ? cell.spawnPos : new float[] {
            cell.gridX * (float) LandRecord.CELL_SIZE + LandRecord.CELL_SIZE * 0.5f,
            cell.gridY * (float) LandRecord.CELL_SIZE + LandRecord.CELL_SIZE * 0.5f, 0f
        };
        List<float[]> path = NavmeshQuery.find(q.world, start[0], start[1], start[2],
            start[0] + 512f, start[1], start[2]);
        System.out.println("path=" + path.size());
        for (float[] wp : path) {
            System.out.println("wp=" + wp[0] + " " + wp[1] + " " + wp[2]);
        }
    }

    private static String pgrdCounts(EsmPathgrid grid) {
        return "pgrd=" + grid.points.size() + " e=" + grid.edges.size();
    }

    private static boolean isInt(String s) {
        try {
            Integer.parseInt(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static String containerKf(String model) {
        String mesh = TexturePaths.normalizeMeshPath(model);
        String anim = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        String kf = TexturePaths.nifToKf(anim);
        return TestData.vfsExists(kf) ? kf : "none";
    }

    private static float fogStart(float density) {
        if (density == 0f) {
            return Float.POSITIVE_INFINITY;
        }
        return DebugVars.exteriorViewDistance * (1f - density);
    }

    private static String xyz(float[] v) {
        return "(" + v[0] + "," + v[1] + "," + v[2] + ")";
    }

    private static String require(String[] args, int i, String usage) {
        if (args.length <= i || args[i].isBlank()) {
            throw new IllegalArgumentException("Usage: " + usage);
        }
        StringBuilder sb = new StringBuilder(args[i]);
        for (int n = i + 1; n < args.length; n++) {
            sb.append(' ').append(args[n]);
        }
        return sb.toString();
    }
}
