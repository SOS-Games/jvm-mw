package io.github.jvmmw.luasvc;

import io.github.jvmmw.actor.Spells;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmPathgrid;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.lua.CellBindings;
import io.github.jvmmw.lua.CoreBindings;
import io.github.jvmmw.lua.MagicBindings;
import io.github.jvmmw.lua.ObjectBindings;
import io.github.jvmmw.lua.UiBindings;
import io.github.jvmmw.lua.WorldBindings;
import io.github.jvmmw.render.ClearCycle;
import io.github.jvmmw.settings.SettingsStore;
import io.github.jvmmw.world.DateTimeManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Static factories returning adapters over the frozen {@code lua/}
 * seam types, backed by real ESM/cell/spell state.
 *
 * <p>DIFFERS (relocation): the research slice proposed these factories
 * under {@code io.github.jvmmw.lua}; that tree was frozen read-only
 * when the parent staged Batch 3, so the adapters live in
 * {@code luasvc} and consume only the public seams. Unimplemented
 * seam methods keep their interface defaults (empty results, never
 * faked success); the blockers are listed in the batch contract
 * Slice 5 deferrals (GMST store, input registry, animation groups,
 * placed-object spawn, pause tags).</p>
 */
public final class LuaServiceAdapters {

    private LuaServiceAdapters() {
    }

    /**
     * Core time/GMST seam from suppliers. {@code settings} is accepted
     * for wiring symmetry but deliberately not consulted: difficulty
     * stays the interface default 0 here and the parent composes
     * {@code CoreBindings.withSettingsStore(settings, seam)} so the
     * (unclamped) store read stays in the frozen factory.
     *
     * <p>DIFFERS (blocker): {@code gmst} delegates to {@code gmstLookup};
     * a null function or null result yields nil, because no GMST store
     * exists in {@code EsmFile} yet. {@code contentFiles}, {@code quit},
     * {@code sendGlobalEvent} and {@code gameLoaded} keep interface
     * defaults (parent-owned in {@code JvmMwApp}).</p>
     */
    // OpenMW apps/openmw/mwlua/corebindings.cpp:59-74 @ f4bec41
    // (addCoreTimeBindings suppliers) and :125-145 (getGMST) and
    // :171 (getGameDifficulty, composed by the parent, see above).
    public static CoreBindings.CoreSeam coreSeam(SettingsStore settings, DoubleSupplier gameTimeSeconds,
            DoubleSupplier simulationTimeSeconds, DoubleSupplier simulationTimeScale, BooleanSupplier worldPaused,
            DoubleSupplier realFrameDuration, Function<String, Object> gmstLookup) {
        return coreSeam(settings, gameTimeSeconds, simulationTimeSeconds, null, simulationTimeScale,
                worldPaused, realFrameDuration, gmstLookup);
    }

    /**
     * As {@link #coreSeam(SettingsStore, DoubleSupplier, DoubleSupplier, DoubleSupplier, BooleanSupplier,
     * DoubleSupplier, Function)} plus the restore setter (upstream
     * {@code luamanagerimp.cpp:750 @ f4bec41}): a finite value from a
     * loaded {@code _simulationTime} slot is forwarded to
     * {@code simulationTimeSetter}; null/non-finite is ignored, so the
     * 7-arg factory above stays a getter-only seam (fail-open).
     */
    public static CoreBindings.CoreSeam coreSeam(SettingsStore settings, DoubleSupplier gameTimeSeconds,
            DoubleSupplier simulationTimeSeconds, DoubleConsumer simulationTimeSetter,
            DoubleSupplier simulationTimeScale, BooleanSupplier worldPaused,
            DoubleSupplier realFrameDuration, Function<String, Object> gmstLookup) {
        return new CoreBindings.CoreSeam() {
            @Override
            public double simulationTime() {
                return simulationTimeSeconds == null ? 0 : simulationTimeSeconds.getAsDouble();
            }

            @Override
            public void setSimulationTime(double seconds) {
                if (simulationTimeSetter != null && Double.isFinite(seconds)) {
                    simulationTimeSetter.accept(seconds);
                }
            }

            @Override
            public double simulationTimeScale() {
                return simulationTimeScale == null ? 1 : simulationTimeScale.getAsDouble();
            }

            @Override
            public double gameTime() {
                return gameTimeSeconds == null ? 0 : gameTimeSeconds.getAsDouble();
            }

            @Override
            public boolean worldPaused() {
                return worldPaused != null && worldPaused.getAsBoolean();
            }

            @Override
            public double realFrameDuration() {
                return realFrameDuration == null ? 0 : realFrameDuration.getAsDouble();
            }

            @Override
            public Object gmst(String setting) {
                return gmstLookup == null ? null : gmstLookup.apply(setting);
            }
        };
    }

    /**
     * Cell seam over the currently loaded cell. Implements only
     * {@code name}/{@code displayName}/{@code gridX}/{@code gridY}/
     * {@code hasWater}/{@code isExterior}/{@code waterLevel}/
     * {@code pathGrid}/{@code knownType}/{@code getAll}; region,
     * worldSpace, quasi-exterior, noSleep, id, hasSky and
     * inSameSpace keep interface defaults because {@code LoadedCell}
     * carries no such fields.
     *
     * <p>DIFFERS: {@code displayName} returns the raw cell name
     * (upstream translates via WindowManager,
     * {@code cellbindings.cpp:93-96}; no translation store here).
     * {@code knownType} accepts the concrete Lua type names of
     * {@code types.cpp:16-36} so the frozen {@code getAll} guard can
     * pass; base names (Actor/Item/Lockable) stay unknown.</p>
     */
    // OpenMW apps/openmw/mwlua/cellbindings.cpp:92-143 @ f4bec41
    // (name/displayName/grid/hasWater/isExterior/waterLevel/pathGrid)
    // and :147-303 (getAll visitor).
    public static CellBindings.Callbacks cellCallbacks(Supplier<EsmFile.LoadedCell> cellNow,
            LuaHandleRegistry handles, EsmFile esmFile) {
        return new CellBindings.Callbacks() {
            @Override
            public String name(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded == null ? "" : loaded.name;
            }

            @Override
            public String displayName(long cell) {
                return name(cell);
            }

            @Override
            public int gridX(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded == null ? 0 : loaded.gridX;
            }

            @Override
            public int gridY(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded == null ? 0 : loaded.gridY;
            }

            @Override
            public boolean hasWater(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded != null && loaded.hasWater;
            }

            // OpenMW apps/openmw/mwlua/cellbindings.cpp:108 @ f4bec41
            // (isExterior; Java stores the negated interior flag).
            @Override
            public boolean isExterior(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded != null && !loaded.interior;
            }

            // cellbindings.cpp:97-99 @ f4bec41 (id/region). Exterior string id
            // is the "gridX,gridY" text; interior is the cell name.
            @Override
            public String id(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                if (loaded == null) {
                    return "";
                }
                return loaded.interior
                        ? loaded.name
                        : loaded.gridX + "," + loaded.gridY;
            }

            @Override
            public String region(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded == null || loaded.region == null || loaded.region.isEmpty()
                        ? null : loaded.region;
            }

            // cellbindings.cpp:114-120 @ f4bec41 (noSleep tag from DATA flags).
            @Override
            public boolean noSleep(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded != null && loaded.noSleep;
            }

            // cellbindings.cpp:105-107 @ f4bec41 (hasSky: exterior or quasi-exterior;
            // quasi flag is not carried, so exterior only).
            @Override
            public boolean hasSky(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded != null && !loaded.interior;
            }

            // cellbindings.cpp:122-128 @ f4bec41 (isInSameSpace): true when the
            // object handle resolves into this same loaded cell.
            @Override
            public boolean inSameSpace(long cell, long objectHandle) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                if (loaded == null || handles == null) {
                    return false;
                }
                CellRef ref = handles.refOf(objectHandle);
                if (ref == null) {
                    return handles.isPlayerHandle(objectHandle);
                }
                return loaded.refs.contains(ref);
            }

            // OpenMW apps/openmw/mwlua/cellbindings.cpp:130-135 @ f4bec41
            // (waterLevel nil without water; -1 means none here).
            @Override
            public Double waterLevel(long cell) {
                EsmFile.LoadedCell loaded = cellFor(cell, cellNow, handles);
                return loaded == null || loaded.waterLevel == -1f ? null : (double) loaded.waterLevel;
            }

            @Override
            public CellBindings.PathGrid pathGrid(long cell) {
                return snapshotPathGrid(cellFor(cell, cellNow, handles));
            }

            @Override
            public boolean knownType(String typeName) {
                return isKnownLuaType(typeName);
            }

            @Override
            public List<Map<String, Object>> getAll(long cell, String typeName) {
                return getAllInCell(cellFor(cell, cellNow, handles), typeName, handles, esmFile);
            }
        };
    }

    // First-sight minting: an unknown handle mints the current cell
    // once, then resolves by identity like OpenMW's CellStore pointer.
    private static EsmFile.LoadedCell cellFor(long handle, Supplier<EsmFile.LoadedCell> cellNow,
            LuaHandleRegistry handles) {
        if (handles != null) {
            EsmFile.LoadedCell loaded = handles.loadedCellOf(handle);
            if (loaded != null) {
                return loaded;
            }
        }
        EsmFile.LoadedCell now = cellNow == null ? null : cellNow.get();
        if (now != null && handles != null && handles.registerLoadedCell(now) == handle) {
            return now;
        }
        return null;
    }

    // OpenMW apps/openmw/mwlua/cellbindings.cpp:137-143 @ f4bec41
    // (pathGrid null when absent or empty). Exterior origins mirror
    // render/PathgridDebug.attach (tile.gridX * CELL_SIZE); interior
    // points carry no origin. Edge validity mirrors
    // PathgridDebug.countValidEdges (self/out-of-range dropped).
    private static CellBindings.PathGrid snapshotPathGrid(EsmFile.LoadedCell cell) {
        if (cell == null) {
            return null;
        }
        record GridAt(EsmPathgrid grid, double originX, double originY) {
        }
        List<GridAt> grids = new ArrayList<>();
        if (cell.interior) {
            if (cell.pathgrid != null && !cell.pathgrid.points.isEmpty()) {
                grids.add(new GridAt(cell.pathgrid, 0, 0));
            }
        } else {
            for (EsmFile.GridTile tile : cell.tiles) {
                if (tile.pathgrid != null && !tile.pathgrid.points.isEmpty()) {
                    grids.add(new GridAt(tile.pathgrid,
                            tile.gridX * (double) LandRecord.CELL_SIZE,
                            tile.gridY * (double) LandRecord.CELL_SIZE));
                }
            }
        }
        if (grids.isEmpty()) {
            return null;
        }
        CellBindings.PathGrid snapshot = new CellBindings.PathGrid();
        int base = 0;
        for (GridAt at : grids) {
            for (EsmPathgrid.Point point : at.grid().points) {
                CellBindings.Point converted = new CellBindings.Point();
                // cellbindings.cpp:312-331: autoGenerated is (mAutogenerated == 0).
                converted.autoGenerated = point.autogenerated == 0;
                converted.relativePosition = new double[] {
                    at.originX() + point.x, at.originY() + point.y, point.z };
                snapshot.points.add(converted);
            }
            int count = at.grid().points.size();
            for (EsmPathgrid.Edge edge : at.grid().edges) {
                if (edge.v0 == edge.v1 || edge.v0 < 0 || edge.v1 < 0 || edge.v0 >= count || edge.v1 >= count) {
                    continue;
                }
                snapshot.edges.add(new int[] { edge.v0 + base, edge.v1 + base });
            }
            base += count;
        }
        return snapshot.points.isEmpty() ? null : snapshot;
    }

    // OpenMW apps/openmw/mwlua/types/types.cpp:16-36 @ f4bec41
    // (ObjectTypeName concrete names; base Actor/Item/Lockable excluded).
    private static boolean isKnownLuaType(String typeName) {
        if (typeName == null) {
            return false;
        }
        return switch (typeName) {
            case "Activator", "Armor", "Book", "Clothing", "Container", "Creature", "Door", "Ingredient",
                    "LevelledCreature", "Light", "Miscellaneous", "NPC", "Potion", "Static", "Weapon",
                    "Apparatus", "Lockpick", "Probe", "Repair", "Player", "Marker" -> true;
            default -> false;
        };
    }

    // OpenMW apps/openmw/mwlua/cellbindings.cpp:151-158 @ f4bec41
    // (visitor skips deleted refs; type filter by live ref type) with
    // types.cpp:108-118 (Player/hidden-marker specials) and :62-105
    // (record code to Lua name). DIFFERS: no live-type divergence
    // model exists for placed refs, so the record type is the type.
    private static List<Map<String, Object>> getAllInCell(EsmFile.LoadedCell cell, String typeName,
            LuaHandleRegistry handles, EsmFile esmFile) {
        if (cell == null) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (CellRef ref : cell.refs) {
            if (ref.deleted) {
                continue;
            }
            String type = luaTypeName(ref, cell, esmFile);
            if (typeName != null && !typeName.equals(type)) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(ObjectBindings.HANDLE_KEY, handles == null ? 0L : handles.registerRef(ref));
            entry.put("recordId", ref.refId);
            entry.put("type", type);
            result.add(entry);
        }
        return result;
    }

    public static String luaTypeName(CellRef ref, EsmFile.LoadedCell cell, EsmFile esmFile) {
        String id = ref.refId == null ? "" : ref.refId;
        if ("Player".equalsIgnoreCase(id)) {
            return "Player";
        }
        if (EsmFile.isHiddenMarker(id)) {
            return "Marker";
        }
        String key = id.toLowerCase(Locale.ROOT);
        if (containsKey(cell == null ? null : cell.npcs, key) || containsKey(esmFile == null ? null : esmFile.npcs, key)) {
            return "NPC";
        }
        if (containsKey(cell == null ? null : cell.creatures, key)
                || containsKey(esmFile == null ? null : esmFile.creatures, key)) {
            return "Creature";
        }
        EsmObject object = lookup(cell == null ? null : cell.objects, key);
        if (object == null && esmFile != null) {
            object = esmFile.objects.get(key);
        }
        if (object == null || object.rec == null) {
            return "Unknown";
        }
        return switch (object.rec) {
            case "ACTI" -> "Activator";
            case "ARMO" -> "Armor";
            case "BOOK" -> "Book";
            case "CLOT" -> "Clothing";
            case "CONT" -> "Container";
            case "DOOR" -> "Door";
            case "INGR" -> "Ingredient";
            case "LIGH" -> "Light";
            case "MISC" -> "Miscellaneous";
            case "ALCH" -> "Potion";
            case "STAT" -> "Static";
            case "WEAP" -> "Weapon";
            case "APPA" -> "Apparatus";
            case "LOCK" -> "Lockpick";
            case "PROB" -> "Probe";
            case "REPA" -> "Repair";
            default -> "Unknown";
        };
    }

    private static boolean containsKey(Map<String, ?> map, String key) {
        return map != null && map.containsKey(key);
    }

    private static EsmObject lookup(Map<String, EsmObject> map, String key) {
        return map == null ? null : map.get(key);
    }

    /**
     * Magic seam over the ESM record stores plus per-actor
     * {@link Spells} resolved by {@code spellsOf} (applied to the
     * boxed {@code Long} handle; the parent owns the actor lookup).
     * Draft creators, power checks and active spells/effects keep
     * interface defaults: no draft store, clock or effect-instance
     * seam reaches this factory. A null {@code spellsOf} (or a null
     * result) makes every spell operation a no-op default.
     *
     * <p>DIFFERS: record maps carry the Java record field names
     * (cost is the stored {@code SPDT} cost); OpenMW's usertype field
     * conversion lives in {@code magicbindings.cpp} record bindings
     * behind userdata the engine cannot return.</p>
     */
    // OpenMW apps/openmw/mwlua/magicbindings.cpp:229-252 @ f4bec41
    // (EFFECT_TYPE + record stores) and :505-678 (actor spells).
    public static MagicBindings.Callbacks magicCallbacks(EsmFile esmFile,
            Function<Object, Spells> spellsOf) {
        return new MagicBindings.Callbacks() {
            @Override
            public List<String[]> effectTypes() {
                return effectTypePairs(esmFile);
            }

            @Override
            public Map<String, Object> spellRecord(String id) {
                EsmSpell spell = findSpell(esmFile, id);
                return spell == null ? null : spellMap(spell);
            }

            @Override
            public List<Map<String, Object>> spellRecords() {
                List<Map<String, Object>> result = new ArrayList<>();
                if (esmFile != null) {
                    for (EsmSpell spell : esmFile.spells.values()) {
                        result.add(spellMap(spell));
                    }
                }
                return result;
            }

            @Override
            public Map<String, Object> enchantmentRecord(String id) {
                EsmEnchantment enchantment = findEnchantment(esmFile, id);
                return enchantment == null ? null : enchantmentMap(enchantment);
            }

            @Override
            public List<Map<String, Object>> enchantmentRecords() {
                List<Map<String, Object>> result = new ArrayList<>();
                if (esmFile != null) {
                    for (EsmEnchantment enchantment : esmFile.enchants.values()) {
                        result.add(enchantmentMap(enchantment));
                    }
                }
                return result;
            }

            @Override
            public Map<String, Object> effectRecord(String id) {
                EsmMagicEffect effect = findEffect(esmFile, id);
                return effect == null ? null : effectMap(effect);
            }

            @Override
            public List<Map<String, Object>> effectRecords() {
                List<Map<String, Object>> result = new ArrayList<>();
                if (esmFile != null) {
                    for (EsmMagicEffect effect : esmFile.magicEffects.values()) {
                        result.add(effectMap(effect));
                    }
                }
                return result;
            }

            @Override
            public boolean isActor(long handle) {
                return spellsFor(spellsOf, handle) != null;
            }

            @Override
            public List<Map<String, Object>> actorSpells(long handle) {
                Spells spells = spellsFor(spellsOf, handle);
                List<Map<String, Object>> result = new ArrayList<>();
                if (spells != null) {
                    for (String id : spells.getSpells()) {
                        Map<String, Object> record = spellRecord(id);
                        if (record != null) {
                            result.add(record);
                        }
                    }
                }
                return result;
            }

            @Override
            public void spellsAdd(long handle, String spellId) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells != null) {
                    spells.addSpell(spellId);
                }
            }

            @Override
            public void spellsRemove(long handle, String spellId) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells != null) {
                    spells.remove(spellId);
                }
            }

            @Override
            public void spellsClear(long handle) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells != null) {
                    spells.removeAllSpells();
                }
            }

            @Override
            public Map<String, Object> selectedSpell(long handle) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells == null) {
                    return null;
                }
                String id = spells.getSelectedSpell();
                return id == null || id.isEmpty() ? null : spellRecord(id);
            }

            @Override
            public int spellType(String spellId) {
                EsmSpell spell = findSpell(esmFile, spellId);
                return spell == null ? 0 : spell.type;
            }

            @Override
            public void setSelectedSpell(long handle, String spellId) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells != null) {
                    spells.setSelectedSpell(spellId);
                }
            }

            @Override
            public void clearSelectedSpell(long handle) {
                Spells spells = spellsFor(spellsOf, handle);
                if (spells != null) {
                    spells.setSelectedSpell(null);
                }
            }
        };
    }

    private static Spells spellsFor(Function<Object, Spells> spellsOf, long handle) {
        return spellsOf == null ? null : spellsOf.apply(Long.valueOf(handle));
    }

    // OpenMW apps/openmw/mwlua/magicbindings.cpp:231-235 @ f4bec41
    // (EFFECT_TYPE index order: indexToName -> indexToRefId text).
    private static List<String[]> effectTypePairs(EsmFile esmFile) {
        List<String[]> pairs = new ArrayList<>();
        for (int i = 0; i < MagicRules.EFFECT_COUNT; i++) {
            String name = MagicRules.effectName(i);
            if (name == null) {
                continue;
            }
            String text = name;
            if (esmFile != null && i < esmFile.magicEffectsByIndex.length) {
                EsmMagicEffect row = esmFile.magicEffectsByIndex[i];
                if (row != null && row.id != null && !row.id.isEmpty()) {
                    text = row.id;
                }
            }
            pairs.add(new String[] { name, text });
        }
        return pairs;
    }

    private static String lowerId(String id) {
        return id == null ? "" : id.toLowerCase(Locale.ROOT);
    }

    private static EsmSpell findSpell(EsmFile esmFile, String id) {
        return esmFile == null ? null : esmFile.spells.get(lowerId(id));
    }

    private static EsmEnchantment findEnchantment(EsmFile esmFile, String id) {
        return esmFile == null ? null : esmFile.enchants.get(lowerId(id));
    }

    private static EsmMagicEffect findEffect(EsmFile esmFile, String id) {
        return esmFile == null ? null : esmFile.magicEffects.get(lowerId(id));
    }

    private static List<Map<String, Object>> effectLineMaps(List<EsmEffect> effects) {
        List<Map<String, Object>> result = new ArrayList<>(effects.size());
        for (EsmEffect line : effects) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("effectId", line.effectId);
            map.put("skill", line.skill);
            map.put("attribute", line.attribute);
            map.put("range", line.range);
            map.put("area", line.area);
            map.put("duration", line.duration);
            map.put("magnMin", line.magnMin);
            map.put("magnMax", line.magnMax);
            result.add(map);
        }
        return result;
    }

    static Map<String, Object> spellMap(EsmSpell spell) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", spell.id);
        map.put("name", spell.name);
        map.put("type", spell.type);
        map.put("cost", spell.storedCost);
        map.put("flags", spell.flags);
        map.put("effects", effectLineMaps(spell.effects));
        return map;
    }

    static Map<String, Object> enchantmentMap(EsmEnchantment enchantment) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", enchantment.id);
        map.put("type", enchantment.type);
        map.put("cost", enchantment.cost);
        map.put("charge", enchantment.charge);
        map.put("flags", enchantment.flags);
        map.put("effects", effectLineMaps(enchantment.effects));
        return map;
    }

    static Map<String, Object> effectMap(EsmMagicEffect effect) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", effect.id);
        map.put("index", effect.index);
        map.put("school", effect.school);
        map.put("baseCost", effect.baseCost);
        map.put("flags", effect.flags);
        map.put("speed", effect.speed);
        map.put("icon", effect.icon);
        return map;
    }

    /**
     * World time/cell seam. {@code advanceTime} routes to the
     * Slice-1 calendar when present, else to the lighting-only
     * {@link ClearCycle}; the parent prefers the calendar (see the
     * batch contract). {@code cellByName}/{@code cells} snapshot the
     * currently loaded cell only: load-on-demand is parent-owned, so
     * an unknown name yields null. Pause tags keep the interface
     * default (no backing registry exists).
     *
     * <p>DIFFERS: snapshots carry handle 0 because this factory's
     * binding signature receives no {@link LuaHandleRegistry}; the
     * parent re-mints real handles when wiring
     * {@code CellBindings.cellTable} snapshots.</p>
     */
    // OpenMW apps/openmw/mwlua/worldbindings.cpp:74-82 @ f4bec41
    // (advanceTime) and :103-124 (cell getters).
    public static WorldBindings.Callbacks worldCallbacks(ClearCycle cycle,
            Supplier<EsmFile.LoadedCell> cellNow, DateTimeManager calendar) {
        return worldCallbacks(cycle, cellNow, calendar, null);
    }

    /**
     * Calendar-backed variant: advanceTime drives the DateTimeManager and
     * writes the six calendar globals (parent wiring for OpenMW
     * worldbindings.cpp:74-82 through datetimemanager.cpp:146-160).
     */
    // OpenMW apps/openmw/mwlua/worldbindings.cpp:74-82 @ f4bec41
    public static WorldBindings.Callbacks worldCallbacks(ClearCycle cycle,
            Supplier<EsmFile.LoadedCell> cellNow, DateTimeManager calendar,
            java.util.Map<String, Float> scriptGlobals) {
        return new WorldBindings.Callbacks() {
            @Override
            public void advanceTime(double hours) {
                io.github.jvmmw.world.CalendarGlobals.advance(calendar, cycle, scriptGlobals, hours);
                if (cycle != null) {
                    cycle.fastForwardWeather();
                }
            }

            @Override
            public Map<String, Object> cellByName(String name) {
                EsmFile.LoadedCell loaded = cellNow == null ? null : cellNow.get();
                if (loaded == null || name == null || !loaded.name.equalsIgnoreCase(name)) {
                    return null;
                }
                return cellSnapshot(loaded);
            }

            @Override
            public List<Map<String, Object>> cells() {
                EsmFile.LoadedCell loaded = cellNow == null ? null : cellNow.get();
                return loaded == null ? List.of() : List.of(cellSnapshot(loaded));
            }
        };
    }

    private static Map<String, Object> cellSnapshot(EsmFile.LoadedCell loaded) {
        Map<String, Object> table = new LinkedHashMap<>();
        table.put("name", loaded.name);
        table.put("id", "");
        table.put("isExterior", !loaded.interior);
        table.put(ObjectBindings.HANDLE_KEY, 0L);
        return table;
    }

    /**
     * UI seam with font size, menu transparency and screen size
     * backed by the real {@link SettingsStore}, everything else
     * delegated.
     *
     * <p>DIFFERS: the contract names
     * {@code UiBindings.withSettingsStore} as the pass-through, but
     * that factory returns the {@code UiBindings} module (its seam is
     * private, no accessor), so it cannot supply this factory's
     * {@code UiSeam} return type. The four settings-backed reads
     * mirror the frozen bodies at {@code UiBindings.java:293-399}
     * (same keys, same absent-key delegate fallback); all other
     * methods delegate verbatim. No window-id mapping is invented
     * here (OpenMW to {@code UiScreen.name()} mapping is parent work).</p>
     */
    // OpenMW apps/openmw/mwlua/uibindings.cpp:80-81 @ f4bec41
    // (default font size, menu transparency) and :233-236 (screen size).
    public static UiBindings.UiSeam uiSeam(SettingsStore settings, UiBindings.UiSeam delegate) {
        UiBindings.UiSeam base = delegate == null ? new UiBindings.UiSeam() {
        } : delegate;
        return new UiBindings.UiSeam() {
            @Override
            public boolean hudVisible() {
                return base.hudVisible();
            }

            @Override
            public void setHudVisible(boolean visible) {
                base.setHudVisible(visible);
            }

            @Override
            public int defaultFontSize() {
                if (settings != null) {
                    try {
                        return settings.guiFontSize();
                    } catch (RuntimeException ignored) {
                        // fall through to the delegate default
                    }
                }
                return base.defaultFontSize();
            }

            @Override
            public double menuTransparency() {
                if (settings != null) {
                    try {
                        return settings.getFloat("menu transparency", "GUI");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.menuTransparency();
            }

            @Override
            public void showMessage(String message, UiBindings.ShowMode mode) {
                base.showMessage(message, mode);
            }

            @Override
            public void showInteractiveMessage(String message) {
                base.showInteractiveMessage(message);
            }

            @Override
            public void printToConsole(String message, UiBindings.Color color) {
                base.printToConsole(message, color);
            }

            @Override
            public void setConsoleMode(String mode) {
                base.setConsoleMode(mode);
            }

            @Override
            public String consoleMode() {
                return base.consoleMode();
            }

            @Override
            public void setConsoleSelectedObject(Object object) {
                base.setConsoleSelectedObject(object);
            }

            @Override
            public void updateAll() {
                base.updateAll();
            }

            @Override
            public void createElement(Object layout, Object options) {
                base.createElement(layout, options);
            }

            @Override
            public int layerCount() {
                return base.layerCount();
            }

            @Override
            public int layerIndexOf(String name) {
                return base.layerIndexOf(name);
            }

            @Override
            public void insertLayerAt(int index, String name, boolean interactive) {
                base.insertLayerAt(index, name, interactive);
            }

            @Override
            public Object registerTexture(String path, Object offset, Object size) {
                return base.registerTexture(path, offset, size);
            }

            @Override
            public int screenWidth() {
                if (settings != null) {
                    try {
                        return settings.getInt("resolution x", "Video");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.screenWidth();
            }

            @Override
            public int screenHeight() {
                if (settings != null) {
                    try {
                        return settings.getInt("resolution y", "Video");
                    } catch (RuntimeException ignored) {
                        // fall through
                    }
                }
                return base.screenHeight();
            }

            @Override
            public void registerSettingsPage(Map<String, Object> options) {
                base.registerSettingsPage(options);
            }

            @Override
            public void removeSettingsPage(Map<String, Object> options) {
                base.removeSettingsPage(options);
            }

            @Override
            public List<String> uiModeStack() {
                return base.uiModeStack();
            }

            @Override
            public void setUiModeStack(List<String> modes, Object arg) {
                base.setUiModeStack(modes, arg);
            }

            @Override
            public List<String> allWindowIds() {
                return base.allWindowIds();
            }

            @Override
            public List<String> allowedWindowIds(String uiMode) {
                return base.allowedWindowIds(uiMode);
            }

            @Override
            public void setWindowDisabled(String window, boolean disabled) {
                base.setWindowDisabled(window, disabled);
            }

            @Override
            public boolean windowVisible(String window) {
                return base.windowVisible(window);
            }
        };
    }
}
