package io.github.jvmmw.luasvc;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import io.github.jvmmw.actor.PlayerStats;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.LandRecord;
import io.github.jvmmw.lua.AnimationBindings;
import io.github.jvmmw.lua.CellBindings;
import io.github.jvmmw.lua.CoreBindings;
import io.github.jvmmw.lua.InputBindings;
import io.github.jvmmw.lua.LuaGameHost;
import io.github.sosgames.engine.lua.LuaApiModule;
import io.github.jvmmw.lua.LuaRuntimeContext;
import io.github.jvmmw.lua.LuaScriptSource;
import io.github.jvmmw.lua.LuaScriptsConfig;
import io.github.jvmmw.lua.MagicBindings;
import io.github.jvmmw.lua.NearbyBindings;
import io.github.jvmmw.lua.ObjectBindings;
import io.github.jvmmw.lua.PlayerBindings;
import io.github.jvmmw.lua.WorldBindings;
import io.github.jvmmw.render.CellSceneBuilder;
import io.github.jvmmw.render.ClearCycle;
import io.github.jvmmw.render.NavmeshQuery;
import io.github.jvmmw.world.DateTimeManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Live adapters between the frozen {@code lua/} binding seams and the
 * running game: placed objects, the player, cells, actors, input,
 * camera, audio, weather, and the core sub-packages. Factories take a
 * {@link Services} bundle (suppliers over app state plus {@link Hooks}
 * for the few operations only the app can perform: teleporting the
 * player-facing camera, activation, sound output).
 *
 * <p>Every adapter degrades to the seam defaults when its backing
 * state is absent (no cell loaded, no builder yet), matching the
 * frozen-seam contract. Record maps use Java field names (DIFFERS,
 * as in {@link LuaServiceAdapters}).</p>
 */
public final class LuaLiveAdapters {

    private LuaLiveAdapters() {
    }

    /** App-owned live state accessors, read fresh on every call. */
    public interface Services {
        LuaHandleRegistry handles();

        Supplier<EsmFile.LoadedCell> cellNow();

        Supplier<EsmFile> esm();

        Supplier<CellSceneBuilder> builder();

        LuaGameHost luaHost();

        LuaRuntimeContext context();

        LuaScriptsConfig config();

        LuaScriptSource scriptSource();

        Hooks hooks();

        /** Shared control-switch state (player/input bindings). */
        default ControlSwitches controlSwitches() {
            return ControlSwitches.shared();
        }
    }

    /** Operations only the app can perform; defaults are safe no-ops. */
    public interface Hooks {
        /** Apply a teleport pose to a ref (same-cell; cross-cell pose is stored on the ref). */
        default void teleportObject(CellRef ref, Object cellOrName, double[] pos, Object rotation,
                boolean onGround) {
            applyRefPose(ref, pos, rotation);
        }

        default void activateBy(long handle, long actorHandle) { }

        default void runStandardActivation(long objectHandle, long actorHandle) { }

        default void runStandardUse(long objectHandle, long actorHandle, boolean force) { }

        default void playSoundById(String soundId, float volume, float pitch) { }

        default void playSoundFile(String path, float volume, float pitch) { }

        default void streamMusic(String path) { }

        default boolean musicPlaying() { return false; }

        default void stopMusic() { }

        default void say(String text) { }

        default boolean sayActive() { return false; }

        default void stopSay() { }

        default void toggleGodMode() { }

        default boolean godMode() { return false; }

        default void toggleAi() { }

        default boolean aiEnabled() { return true; }

        default void toggleCollision() { }

        default boolean collisionEnabled() { return true; }

        default void toggleMwScript() { }

        default boolean mwScriptEnabled() { return true; }

        default void reloadLua() { }

        default void toggleRenderMode(int mode) { }

        default void setNavMeshRenderMode(int mode) { }

        default void triggerShaderReload() { }

        default void setShaderHotReloadEnabled(boolean enabled) { }

        /** Push camera state changes (mode/yaw/pitch/...) into the real camera. */
        default void applyCamera(CameraState state) { }

        default Map<String, Object> createObject(String recordId, int count) { return null; }

        default Map<String, Object> createRecord(String type, Map<String, Object> fields) { return null; }

        default double[] playerPositionTes() { return new double[]{0, 0, 0}; }

        // types/npc.cpp:242-262 @ f4bec41: per-NPC werewolf flag by handle.
        default boolean npcIsWerewolf(long handle) { return false; }

        default void npcSetWerewolf(long handle, boolean werewolf) { }

        default void quit() { }
    }

    /** Mutable camera mirror synced by the app each frame (cameraBindings). */
    public static final class CameraState {
        public int mode = 1;
        public Integer queuedMode;
        public double yaw;
        public double pitch;
        public double roll;
        public double extraYaw;
        public double extraPitch;
        public double extraRoll;
        public double[] position = new double[3];
        public double[] trackedPosition = new double[3];
        public double[] projectionOffset = new double[3];
        public double thirdPersonDistance;
        public double preferredThirdPersonDistance;
        public double[] firstPersonOffset = {0, 0, -20};
        public double[] focalPreferredOffset = new double[2];
        public double focalTransitionSpeed;
        public int collisionType;
        public double baseFieldOfView;
        public double fieldOfView;
        public double baseViewDistance;
        public double viewDistance;
        public boolean showCrosshair = true;
        public boolean allowDeferredRotation = true;
        /** Unit forward/right/up in TES axes, refreshed with yaw/pitch sync. */
        public double[] forward = {0, 1, 0};
        public double[] right = {1, 0, 0};
        public double[] up = {0, 0, 1};
    }

    /** Control-switch flags by name (playercontrols etc.); all on by default. */
    public static final class ControlSwitches {
        private static final ControlSwitches SHARED = new ControlSwitches();
        private final Map<String, Boolean> values = new LinkedHashMap<>();

        public static ControlSwitches shared() {
            return SHARED;
        }

        public static ControlSwitches create() {
            return new ControlSwitches();
        }

        public boolean get(String key) {
            return values.getOrDefault(key, true);
        }

        public void set(String key, boolean value) {
            values.put(key, value);
        }
    }

    // ------------------------------------------------------------ object seam

    // OpenMW apps/openmw/mwlua/objectbindings.cpp:279-689 @ f4bec41.
    public static ObjectBindings.Callbacks objectCallbacks(Services services) {
        Objects adapter = new Objects(services);
        return adapter;
    }

    private static final class Objects implements ObjectBindings.Callbacks {
        private final Services services;
        private final CellBindings.Callbacks cellCallbacks;

        Objects(Services services) {
            this.services = services;
            this.cellCallbacks = LuaServiceAdapters.cellCallbacks(
                    services.cellNow(), services.handles(), services.esm() == null ? null : services.esm().get());
        }

        private CellRef refOf(long handle) {
            LuaHandleRegistry handles = services.handles();
            return handles == null ? null : handles.refOf(handle);
        }

        private boolean isPlayer(long handle) {
            LuaHandleRegistry handles = services.handles();
            return handles != null && handles.isPlayerHandle(handle);
        }

        private EsmFile.LoadedCell cellNow() {
            return services.cellNow() == null ? null : services.cellNow().get();
        }

        private EsmFile esm() {
            return services.esm() == null ? null : services.esm().get();
        }

        private CellSceneBuilder builder() {
            return services.builder() == null ? null : services.builder().get();
        }

        private String typeName(long handle) {
            if (isPlayer(handle)) {
                return "Player";
            }
            CellRef ref = refOf(handle);
            return ref == null ? "" : LuaServiceAdapters.luaTypeName(ref, cellNow(), esm());
        }

        @Override
        public String objectId(long handle) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                return String.valueOf(ref.frmr);
            }
            return isPlayer(handle) ? "player" : "";
        }

        @Override
        public String contentFile(long handle) {
            return refOf(handle) == null && !isPlayer(handle) ? null : "morrowind.esm";
        }

        @Override
        public boolean isValid(long handle) {
            if (isPlayer(handle)) {
                return true;
            }
            CellRef ref = refOf(handle);
            return ref != null && !ref.deleted;
        }

        @Override
        public String recordId(long handle) {
            if (isPlayer(handle)) {
                return "player";
            }
            CellRef ref = refOf(handle);
            return ref == null ? "" : ref.refId;
        }

        @Override
        public String globalVariable(long handle) {
            CellRef ref = refOf(handle);
            return ref == null || ref.globalVariable == null || ref.globalVariable.isEmpty()
                    ? null : ref.globalVariable;
        }

        @Override
        public Map<String, Object> cell(long handle) {
            EsmFile.LoadedCell loaded = cellNow();
            if (loaded == null) {
                return null;
            }
            CellRef ref = refOf(handle);
            if (ref != null && !loaded.refs.contains(ref)) {
                return null;
            }
            LuaHandleRegistry handles = services.handles();
            long cellHandle = handles == null ? 0 : handles.registerLoadedCell(loaded);
            return CellBindings.cellTable(cellHandle, cellCallbacks);
        }

        @Override
        public Map<String, Object> parentContainer(long handle) {
            return null;
        }

        @Override
        public double[] position(long handle) {
            if (isPlayer(handle)) {
                return services.hooks().playerPositionTes();
            }
            CellRef ref = refOf(handle);
            if (ref == null) {
                return new double[]{0, 0, 0};
            }
            CellSceneBuilder builder = builder();
            float[] live = builder == null ? null : builder.luaActorPositionTes(ref);
            if (live != null) {
                return new double[]{live[0], live[1], live[2]};
            }
            return new double[]{ref.pos[0], ref.pos[1], ref.pos[2]};
        }

        @Override
        public double scale(long handle) {
            CellRef ref = refOf(handle);
            return ref == null ? 0 : ref.scale;
        }

        @Override
        public double[] rotation(long handle) {
            CellRef ref = refOf(handle);
            if (ref == null) {
                return new double[]{0, 0, 0, 1};
            }
            return eulerXyzToQuaternion(ref.rot[0], ref.rot[1], ref.rot[2]);
        }

        @Override
        public Map<String, Object> startingCell(long handle) {
            return cell(handle);
        }

        @Override
        public double[] startingPosition(long handle) {
            CellRef ref = refOf(handle);
            return ref == null ? new double[]{0, 0, 0}
                    : new double[]{ref.startPos[0], ref.startPos[1], ref.startPos[2]};
        }

        @Override
        public double[] startingRotation(long handle) {
            CellRef ref = refOf(handle);
            if (ref == null) {
                return new double[]{0, 0, 0, 1};
            }
            return eulerXyzToQuaternion(ref.startRot[0], ref.startRot[1], ref.startRot[2]);
        }

        @Override
        public Map<String, Object> boundingBox(long handle) {
            return null;
        }

        @Override
        public String type(long handle) {
            return typeName(handle);
        }

        @Override
        public int count(long handle) {
            if (isPlayer(handle)) {
                return 1;
            }
            CellRef ref = refOf(handle);
            return ref == null ? 0 : Math.max(0, ref.count);
        }

        @Override
        public int rawCount(long handle) {
            if (isPlayer(handle)) {
                return 1;
            }
            CellRef ref = refOf(handle);
            return ref == null ? 0 : ref.count;
        }

        @Override
        public boolean isRemoved(long handle) {
            CellRef ref = refOf(handle);
            return ref != null && ref.deleted;
        }

        @Override
        public boolean isEnabled(long handle) {
            if (isPlayer(handle)) {
                return true;
            }
            CellRef ref = refOf(handle);
            return ref != null && ref.enabled;
        }

        @Override
        public void setEnabled(long handle, boolean enable) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                ref.enabled = enable;
            }
        }

        @Override
        public void setScale(long handle, double scale) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                ref.scale = (float) scale;
            }
        }

        @Override
        public void sendEvent(long handle, String eventName, Object eventData) {
            LuaGameHost host = services.luaHost();
            if (host == null) {
                return;
            }
            LuaHandleRegistry handles = services.handles();
            String key = handles == null ? null : handles.keyOfHandle(handle);
            if (key != null) {
                host.sendLocalEvent(key, eventName, eventData);
            }
            if (isPlayer(handle)) {
                host.sendPlayerEvent(eventName, eventData);
            }
        }

        @Override
        public void activateBy(long handle, long actorHandle) {
            services.hooks().activateBy(handle, actorHandle);
        }

        @Override
        public void teleport(long handle, Object cellOrName, double[] pos, Object rotation, boolean onGround) {
            if (isPlayer(handle)) {
                services.hooks().teleportObject(null, cellOrName, pos, rotation, onGround);
                return;
            }
            CellRef ref = refOf(handle);
            if (ref != null) {
                // Draft objects (world.createObject) join the loaded cell on
                // first teleport into it (worldbindings.cpp @ f4bec41).
                EsmFile.LoadedCell loaded = cellNow();
                if (ref.frmr < 0 && loaded != null && targetsCurrentCell(services, cellOrName)) {
                    int maxFrmr = 0;
                    for (CellRef other : loaded.refs) {
                        maxFrmr = Math.max(maxFrmr, other.frmr);
                    }
                    ref.frmr = maxFrmr + 1;
                    ref.enabled = true;
                    loaded.refs.add(ref);
                    LuaHandleRegistry handles = services.handles();
                    if (handles != null) {
                        handles.registerRef(ref);
                    }
                    if (pos != null && pos.length >= 3) {
                        snapRefStart(ref, pos);
                    }
                }
                services.hooks().teleportObject(ref, cellOrName, pos, rotation, onGround);
                CellSceneBuilder builder = builder();
                if (builder != null && pos != null && pos.length >= 3) {
                    builder.luaTeleportActorTo(ref, (float) pos[0], (float) pos[1], (float) pos[2]);
                }
            }
        }

        @Override
        public void removeObject(long handle, int countToRemove) {
            CellRef ref = refOf(handle);
            if (ref == null) {
                return;
            }
            ref.count -= countToRemove;
            if (ref.count <= 0) {
                ref.count = 0;
                ref.deleted = true;
            }
        }

        @Override
        public Map<String, Object> split(long handle, int count) {
            CellRef ref = refOf(handle);
            EsmFile.LoadedCell loaded = cellNow();
            LuaHandleRegistry handles = services.handles();
            if (ref == null || loaded == null || handles == null || count <= 0 || ref.count < count) {
                return null;
            }
            CellRef copy = new CellRef();
            copy.refId = ref.refId;
            copy.scale = ref.scale;
            copy.enabled = ref.enabled;
            copy.teleport = ref.teleport;
            copy.destCell = ref.destCell;
            System.arraycopy(ref.pos, 0, copy.pos, 0, 3);
            System.arraycopy(ref.rot, 0, copy.rot, 0, 3);
            System.arraycopy(ref.startPos, 0, copy.startPos, 0, 3);
            System.arraycopy(ref.startRot, 0, copy.startRot, 0, 3);
            copy.lockLevel = ref.lockLevel;
            copy.locked = ref.locked;
            copy.key = ref.key;
            copy.count = count;
            int maxFrmr = 0;
            for (CellRef other : loaded.refs) {
                maxFrmr = Math.max(maxFrmr, other.frmr);
            }
            copy.frmr = maxFrmr + 1;
            ref.count -= count;
            loaded.refs.add(copy);
            long newHandle = handles.registerRef(copy);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put(ObjectBindings.HANDLE_KEY, newHandle);
            entry.put("recordId", copy.refId);
            entry.put("type", typeName(newHandle));
            return entry;
        }

        @Override
        public void moveInto(long handle, long destHandle) {
            // DIFFERS: container stores are not exposed to this adapter;
            // moving whole stacks between containers is a no-op here.
        }

        @Override
        public void addScript(long handle, String path, Object initData) {
            LuaGameHost host = services.luaHost();
            LuaHandleRegistry handles = services.handles();
            if (host == null || handles == null) {
                return;
            }
            String key = handles.keyOfHandle(handle);
            if (key == null) {
                return;
            }
            LuaScriptsConfig.Entry entry = new LuaScriptsConfig.Entry(
                    LuaScriptsConfig.normalize(path), Set.of(LuaScriptsConfig.Flag.CUSTOM), Set.of());
            host.attachLocalScripts(key, handle, List.of(entry));
        }

        @Override
        public boolean hasScript(long handle, String path) {
            LuaGameHost host = services.luaHost();
            LuaHandleRegistry handles = services.handles();
            if (host == null || handles == null) {
                return false;
            }
            String key = handles.keyOfHandle(handle);
            return key != null && host.hasLocalScript(key, LuaScriptsConfig.normalize(path));
        }

        @Override
        public void removeScript(long handle, String path) {
            LuaGameHost host = services.luaHost();
            LuaHandleRegistry handles = services.handles();
            if (host == null || handles == null) {
                return;
            }
            String key = handles.keyOfHandle(handle);
            if (key != null) {
                host.removeLocalScript(key, LuaScriptsConfig.normalize(path));
            }
        }

        @Override
        public boolean scriptKnown(String path) {
            String normalized = LuaScriptsConfig.normalize(path);
            LuaScriptsConfig config = services.config();
            if (config != null) {
                for (LuaScriptsConfig.Entry entry : config.entries()) {
                    if (entry.path().equals(normalized)) {
                        return true;
                    }
                }
            }
            LuaScriptSource source = services.scriptSource();
            return source != null && source.read(normalized) != null;
        }

        @Override
        public boolean scriptCustom(String path) {
            String normalized = LuaScriptsConfig.normalize(path);
            LuaScriptsConfig config = services.config();
            if (config == null) {
                return false;
            }
            for (LuaScriptsConfig.Entry entry : config.entries()) {
                if (entry.path().equals(normalized)) {
                    return entry.isCustom();
                }
            }
            return false;
        }

        @Override
        public boolean scriptAutostart(String path) {
            String normalized = LuaScriptsConfig.normalize(path);
            LuaScriptsConfig config = services.config();
            if (config == null) {
                return false;
            }
            for (LuaScriptsConfig.Entry entry : config.entries()) {
                if (entry.path().equals(normalized)) {
                    return entry.isGlobal() || entry.isMenu() || entry.isPlayer() || entry.isLoad()
                            || !entry.types().isEmpty();
                }
            }
            return false;
        }

        @Override
        public boolean isStaticType(long handle) {
            return "Static".equals(typeName(handle));
        }

        @Override
        public String ownerRecordId(long handle) {
            CellRef ref = refOf(handle);
            return ref == null || ref.owner == null || ref.owner.isEmpty() ? null : ref.owner;
        }

        @Override
        public void setOwnerRecordId(long handle, String ownerId) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                ref.owner = ownerId == null ? "" : ownerId;
            }
        }

        @Override
        public String ownerFactionId(long handle) {
            CellRef ref = refOf(handle);
            return ref == null || ref.faction == null || ref.faction.isEmpty() ? null : ref.faction;
        }

        @Override
        public void setOwnerFactionId(long handle, String factionId) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                ref.faction = factionId == null ? "" : factionId;
            }
        }

        @Override
        public Long ownerFactionRank(long handle) {
            CellRef ref = refOf(handle);
            return ref == null || ref.factionRank < 0 ? null : (long) ref.factionRank;
        }

        @Override
        public void setOwnerFactionRank(long handle, long rank) {
            CellRef ref = refOf(handle);
            if (ref != null) {
                ref.factionRank = (int) rank;
            }
        }
    }

    // Euler XYZ (TES placement) to quaternion (x,y,z,w), intrinsic X then Y then Z.
    static double[] eulerXyzToQuaternion(double x, double y, double z) {
        double cx = Math.cos(x / 2), sx = Math.sin(x / 2);
        double cy = Math.cos(y / 2), sy = Math.sin(y / 2);
        double cz = Math.cos(z / 2), sz = Math.sin(z / 2);
        double w = cx * cy * cz + sx * sy * sz;
        double qx = sx * cy * cz - cx * sy * sz;
        double qy = cx * sy * cz + sx * cy * sz;
        double qz = cx * cy * sz - sx * sy * cz;
        return new double[]{qx, qy, qz, w};
    }

    // Quaternion (x,y,z,w) to euler XYZ radians (matches eulerXyzToQuaternion inverse).
    static double[] quaternionToEulerXyz(double x, double y, double z, double w) {
        double sinY = 2 * (w * y + z * x);
        double yawY = Math.abs(sinY) >= 1 ? Math.copySign(Math.PI / 2, sinY) : Math.asin(sinY);
        double sinX = 2 * (w * x - y * z);
        double cosX = 1 - 2 * (x * x + y * y);
        double pitchX = Math.atan2(sinX, cosX);
        double sinZ = 2 * (w * z - x * y);
        double cosZ = 1 - 2 * (y * y + z * z);
        double rollZ = Math.atan2(sinZ, cosZ);
        return new double[]{pitchX, yawY, rollZ};
    }

    /**
     * Apply a Lua teleport pose to a ref: pos sets the live pose; rotation
     * accepts an euler list (3), a quaternion list (4), or a transform map
     * with a {@code rotation} list. Start pose is preserved for saves.
     */
    // Promoted drafts take their teleport pose as start pose (save identity).
    private static void snapRefStart(CellRef ref, double[] pos) {
        ref.startPos[0] = (float) pos[0];
        ref.startPos[1] = (float) pos[1];
        ref.startPos[2] = (float) pos[2];
    }

    public static void applyRefPose(CellRef ref, double[] pos, Object rotation) {
        if (ref == null) {
            return;
        }
        if (pos != null && pos.length >= 3) {
            ref.pos[0] = (float) pos[0];
            ref.pos[1] = (float) pos[1];
            ref.pos[2] = (float) pos[2];
        }
        List<?> rotList = null;
        if (rotation instanceof List<?> list) {
            rotList = list;
        } else if (rotation instanceof Map<?, ?> map && map.get("rotation") instanceof List<?> nested) {
            rotList = nested;
        }
        if (rotList == null) {
            return;
        }
        if (rotList.size() == 3) {
            ref.rot[0] = (float) num(rotList.get(0));
            ref.rot[1] = (float) num(rotList.get(1));
            ref.rot[2] = (float) num(rotList.get(2));
        } else if (rotList.size() == 4) {
            double[] euler = quaternionToEulerXyz(
                    num(rotList.get(0)), num(rotList.get(1)), num(rotList.get(2)), num(rotList.get(3)));
            ref.rot[0] = (float) euler[0];
            ref.rot[1] = (float) euler[1];
            ref.rot[2] = (float) euler[2];
        }
    }

    public static double num(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    /** Lua type name to .omwscripts type tag (configuration.cpp:27-45 @ f4bec41). */
    public static String typeTagOf(String luaType) {
        if (luaType == null) {
            return "";
        }
        return switch (luaType) {
            case "Npc" -> "NPC";
            case "Miscellaneous" -> "MISC_ITEM";
            default -> luaType.toUpperCase(Locale.ROOT);
        };
    }

    // ------------------------------------------------------------ self module

    /**
     * Per-script {@code openmw.self} (localscripts.cpp initializeSelfPackage
     * @ f4bec41): data fields snapshot the object at attach time (recordId,
     * type, id); mutator functions delegate to the object callbacks with the
     * captured handle. Colon calls pass the self table as argument 1, which
     * these ignore. DIFFERS: upstream fields are live userdata reads;
     * position/rotation here are functions (as in openmw.objects).
     */
    public static LuaApiModule selfModule(Services services, ObjectBindings.Callbacks objects,
            PlayerBindings.Callbacks player, String objectKey, long handle, boolean isPlayer) {
        return new LuaApiModule() {
            @Override
            public String name() {
                return "openmw.self";
            }

            @Override
            public void install(io.github.sosgames.engine.lua.LuaBindings api) {
                api.string("recordId", objects.recordId(handle));
                api.string("type", objects.type(handle));
                api.string("id", objects.objectId(handle));
                api.number("handle", (double) handle);
                api.function("object", args -> ObjectBindings.handleTable(handle,
                        java.util.Map.of("recordId", objects.recordId(handle), "type", objects.type(handle))));
                api.function("position", args -> ObjectBindings.vec(objects.position(handle)));
                api.function("rotation", args -> ObjectBindings.vec(objects.rotation(handle)));
                api.function("cell", args -> objects.cell(handle));
                api.function("scale", args -> objects.scale(handle));
                api.function("count", args -> (long) objects.count(handle));
                api.function("isValid", args -> objects.isValid(handle));
                api.function("isEnabled", args -> objects.isEnabled(handle));
                api.function("sendEvent", args -> {
                    objects.sendEvent(handle, args.string(1), args.value(2));
                    return null;
                });
                api.function("activateBy", args -> {
                    objects.activateBy(handle, ObjectBindings.handleId(args, 1));
                    return null;
                });
                api.function("teleport", args -> {
                    Object rotation = null;
                    boolean onGround = false;
                    Object options = args.value(3);
                    if (options instanceof Map<?, ?> map) {
                        @SuppressWarnings("unchecked")
                        java.util.Map<String, Object> typed = (java.util.Map<String, Object>) map;
                        rotation = typed.get("rotation");
                        onGround = ObjectBindings.optBool(typed, "onGround", false);
                    } else if (options != null) {
                        rotation = options;
                    }
                    objects.teleport(handle, args.value(1), NearbyBindings.vec(args, 2), rotation, onGround);
                    return null;
                });
                api.function("remove", args -> {
                    int count = args.isNil(1) ? objects.count(handle) : (int) args.number(1);
                    objects.removeObject(handle, count);
                    return null;
                });
                api.function("setEnabled", args -> {
                    objects.setEnabled(handle, args.bool(1));
                    return null;
                });
                api.function("setScale", args -> {
                    objects.setScale(handle, args.number(1));
                    return null;
                });
                api.function("addScript", args -> {
                    objects.addScript(handle, args.string(1), args.value(2));
                    return null;
                });
                api.function("hasScript", args -> objects.hasScript(handle, args.string(1)));
                api.function("removeScript", args -> {
                    objects.removeScript(handle, args.string(1));
                    return null;
                });
                if (isPlayer && player != null) {
                    installPlayerSelf(api, player, handle);
                }
            }
        };
    }

    // Player-container self: player object methods with the captured handle.
    private static void installPlayerSelf(io.github.sosgames.engine.lua.LuaBindings api,
            PlayerBindings.Callbacks player, long handle) {
        api.function("getCrimeLevel", args -> (long) player.crimeLevel(handle));
        api.function("setCrimeLevel", args -> {
            player.setCrimeLevel(handle, (int) args.number(1));
            return null;
        });
        api.function("addJournalEntry", args -> {
            player.addJournalEntry(handle, args.string(1), (int) args.number(2),
                    args.isNil(3) ? null : ObjectBindings.handleId(args, 3));
            return null;
        });
        api.function("getControlSwitch", args -> player.getControlSwitch(handle, args.string(1)));
        api.function("setControlSwitch", args -> {
            player.setControlSwitch(handle, args.string(1), args.bool(2));
            return null;
        });
    }

    // Player mutability gates (player.cpp:294,388-392,400-402,479-481 @ f4bec41),
    // as static helpers for the app-owned PlayerCallbacks.
    public static boolean playerIsGlobalOrSelf(LuaRuntimeContext context, long handle) {
        if (context == null) {
            return false;
        }
        return switch (context.kind() == null ? LuaRuntimeContext.Kind.GLOBAL : context.kind()) {
            case GLOBAL, LOAD -> true;
            case LOCAL, PLAYER -> handle == context.selfHandle();
            case MENU -> false;
        };
    }

    public static boolean playerIsGlobal(LuaRuntimeContext context, long handle) {
        return context != null
                && (context.kind() == LuaRuntimeContext.Kind.GLOBAL
                || context.kind() == LuaRuntimeContext.Kind.LOAD);
    }

    public static boolean playerIsLocalNonSelf(LuaRuntimeContext context, long handle) {
        return context != null
                && context.kind() == LuaRuntimeContext.Kind.LOCAL
                && handle != context.selfHandle();
    }

    // ------------------------------------------------------------ world seam

    private static final Set<String> LUA_PAUSE_TAGS = new LinkedHashSet<>();

    /** Tags from world.pause calls; app may fold this into its paused state. */
    public static Set<String> pausedTags() {
        return Set.copyOf(LUA_PAUSE_TAGS);
    }

    public static boolean isPausedByLua() {
        return !LUA_PAUSE_TAGS.isEmpty();
    }

    // OpenMW apps/openmw/mwlua/worldbindings.cpp:60-286 @ f4bec41.
    public static WorldBindings.Callbacks worldCallbacks(Services services, ClearCycle cycle,
            DateTimeManager calendar, Map<String, Float> scriptGlobals) {
        WorldBindings.Callbacks base = LuaServiceAdapters.worldCallbacks(
                cycle, services.cellNow(), calendar, scriptGlobals);
        CellBindings.Callbacks cellCallbacks = LuaServiceAdapters.cellCallbacks(
                services.cellNow(), services.handles(),
                services.esm() == null ? null : services.esm().get());
        List<CellRef> drafts = new ArrayList<>();
        return new WorldBindings.Callbacks() {
            private Map<String, Object> snapshot(EsmFile.LoadedCell loaded) {
                LuaHandleRegistry handles = services.handles();
                long handle = handles == null ? 0 : handles.registerLoadedCell(loaded);
                return CellBindings.cellTable(handle, cellCallbacks);
            }

            private EsmFile.LoadedCell loaded() {
                return services.cellNow() == null ? null : services.cellNow().get();
            }

            @Override
            public void advanceTime(double hours) {
                base.advanceTime(hours);
            }

            @Override
            public void setGameTimeScale(double scale) {
                if (calendar != null) {
                    calendar.setGameTimeScale((float) scale);
                }
            }

            @Override
            public void setSimulationTimeScale(double scale) {
                if (calendar != null) {
                    calendar.setSimulationTimeScale((float) scale);
                }
            }

            @Override
            public void pause(String tag) {
                if (calendar != null) {
                    calendar.pause(tag);
                } else {
                    LUA_PAUSE_TAGS.add(tag);
                }
            }

            @Override
            public void unpause(String tag) {
                if (calendar != null) {
                    calendar.unpause(tag);
                } else {
                    LUA_PAUSE_TAGS.remove(tag);
                }
            }

            @Override
            public List<String> pausedTags() {
                return calendar != null
                        ? List.copyOf(calendar.getPausedTags())
                        : List.copyOf(LUA_PAUSE_TAGS);
            }

            @Override
            public boolean gameInitialized() {
                LuaGameHost host = services.luaHost();
                return host != null && host.initialized();
            }

            @Override
            public Map<String, Object> cellByName(String name) {
                EsmFile.LoadedCell loaded = loaded();
                return loaded != null && name != null && loaded.name.equalsIgnoreCase(name)
                        ? snapshot(loaded) : null;
            }

            @Override
            public Map<String, Object> cellById(String stringId) {
                EsmFile.LoadedCell loaded = loaded();
                if (loaded == null || stringId == null) {
                    return null;
                }
                if (loaded.name.equalsIgnoreCase(stringId)) {
                    return snapshot(loaded);
                }
                int[] grid = parseGrid(stringId);
                return grid != null && !loaded.interior && loaded.gridX == grid[0] && loaded.gridY == grid[1]
                        ? snapshot(loaded) : null;
            }

            @Override
            public Map<String, Object> exteriorCell(int x, int y, Object cellOrName) {
                EsmFile.LoadedCell loaded = loaded();
                return loaded != null && !loaded.interior && loaded.gridX == x && loaded.gridY == y
                        ? snapshot(loaded) : null;
            }

            @Override
            public List<Map<String, Object>> cells() {
                EsmFile.LoadedCell loaded = loaded();
                return loaded == null ? List.of() : List.of(snapshot(loaded));
            }

            @Override
            public List<Map<String, Object>> activeActors() {
                CellSceneBuilder builder = services.builder() == null ? null : services.builder().get();
                LuaHandleRegistry handles = services.handles();
                if (builder == null || handles == null) {
                    return List.of();
                }
                List<Map<String, Object>> out = new ArrayList<>();
                for (CellRef ref : builder.luaActorCellRefs()) {
                    long handle = handles.registerRef(ref);
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put(ObjectBindings.HANDLE_KEY, handle);
                    entry.put("recordId", ref.refId);
                    entry.put("type", LuaServiceAdapters.luaTypeName(ref, loaded(), esmOrNull()));
                    out.add(entry);
                }
                return out;
            }

            private EsmFile esmOrNull() {
                return services.esm() == null ? null : services.esm().get();
            }

            @Override
            public List<Map<String, Object>> players() {
                LuaHandleRegistry handles = services.handles();
                if (handles == null) {
                    return List.of();
                }
                Map<String, Object> player = new LinkedHashMap<>();
                player.put(ObjectBindings.HANDLE_KEY, handles.playerHandle());
                player.put("recordId", "player");
                player.put("type", "Player");
                return List.of(player);
            }

            @Override
            public Map<String, Object> createObject(String recordId, int count) {
                Map<String, Object> hooked = services.hooks().createObject(recordId, count);
                if (hooked != null) {
                    return hooked;
                }
                LuaHandleRegistry handles = services.handles();
                if (handles == null) {
                    return null;
                }
                CellRef draft = new CellRef();
                draft.refId = recordId;
                draft.count = count;
                draft.enabled = false;
                draft.frmr = -(drafts.size() + 1);
                drafts.add(draft);
                long handle = handles.registerRef(draft);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put(ObjectBindings.HANDLE_KEY, handle);
                entry.put("recordId", recordId);
                entry.put("type", draftType(recordId));
                return entry;
            }

            private String draftType(String recordId) {
                EsmFile esm = esmOrNull();
                if (esm == null) {
                    return "Unknown";
                }
                String key = recordId == null ? "" : recordId.toLowerCase(Locale.ROOT);
                if (esm.npcs.containsKey(key)) {
                    return "NPC";
                }
                if (esm.creatures.containsKey(key)) {
                    return "Creature";
                }
                EsmObject object = esm.objects.get(key);
                if (object == null) {
                    return "Unknown";
                }
                CellRef probe = new CellRef();
                probe.refId = recordId;
                return LuaServiceAdapters.luaTypeName(probe, null, esm);
            }

            @Override
            public Map<String, Object> objectByFormId(String formId) {
                return formIdObject(services, formId);
            }

            @Override
            public Map<String, Object> createRecord(String type, Map<String, Object> fields) {
                return services.hooks().createRecord(type, fields);
            }

            @Override
            public void runStandardActivation(long objectHandle, long actorHandle) {
                services.hooks().runStandardActivation(objectHandle, actorHandle);
            }

            @Override
            public void runStandardUse(long objectHandle, long actorHandle, boolean force) {
                services.hooks().runStandardUse(objectHandle, actorHandle, force);
            }
        };
    }

    /** Object handle table for a contents-file form id ("<index>:<refnum>" or plain refnum). */
    public static Map<String, Object> formIdObject(Services services, String formId) {
        EsmFile.LoadedCell loaded = services.cellNow() == null ? null : services.cellNow().get();
        LuaHandleRegistry handles = services.handles();
        if (loaded == null || handles == null || formId == null) {
            return null;
        }
        String text = formId.trim();
        int colon = text.indexOf(':');
        String refText = colon >= 0 ? text.substring(colon + 1) : text;
        int refNum;
        try {
            refNum = Integer.parseInt(refText.trim());
        } catch (NumberFormatException notDecimal) {
            try {
                refNum = (int) Long.parseLong(refText.trim(), 16);
            } catch (NumberFormatException notHex) {
                return null;
            }
        }
        for (CellRef ref : loaded.refs) {
            if (ref.frmr == refNum && !ref.deleted) {
                long handle = handles.registerRef(ref);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put(ObjectBindings.HANDLE_KEY, handle);
                entry.put("recordId", ref.refId);
                entry.put("type", LuaServiceAdapters.luaTypeName(ref, loaded,
                        services.esm() == null ? null : services.esm().get()));
                return entry;
            }
        }
        return null;
    }

    static int[] parseGrid(String text) {
        String[] parts = text.trim().split(",", -1);
        if (parts.length != 2) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** True when a teleport target names the currently loaded cell. */
    public static boolean targetsCurrentCell(Services services, Object cellOrName) {
        EsmFile.LoadedCell loaded = services.cellNow() == null ? null : services.cellNow().get();
        if (loaded == null || cellOrName == null) {
            return false;
        }
        if (cellOrName instanceof String name) {
            if (loaded.name.equalsIgnoreCase(name)) {
                return true;
            }
            int[] grid = parseGrid(name);
            return grid != null && !loaded.interior && loaded.gridX == grid[0] && loaded.gridY == grid[1];
        }
        if (cellOrName instanceof Map<?, ?> map && map.get(ObjectBindings.HANDLE_KEY) instanceof Number number) {
            LuaHandleRegistry handles = services.handles();
            return handles != null && handles.loadedCellOf(number.longValue()) == loaded;
        }
        return false;
    }

    // ------------------------------------------------------------ core sub-packages

    private static EsmFile.LoadedCell loadedCell(Services services) {
        return services.cellNow() == null ? null : services.cellNow().get();
    }

    private static EsmFile esmOf(Services services) {
        return services.esm() == null ? null : services.esm().get();
    }

    private static LandRecord landAt(EsmFile.LoadedCell loaded, double tesX, double tesY) {
        if (loaded == null) {
            return null;
        }
        int gx = io.github.jvmmw.esm.LandRecord.cellGrid((float) tesX);
        int gy = io.github.jvmmw.esm.LandRecord.cellGrid((float) tesY);
        for (LandRecord land : loaded.lands) {
            if (land.gridX == gx && land.gridY == gy) {
                return land;
            }
        }
        return loaded.land != null && loaded.land.gridX == gx && loaded.land.gridY == gy ? loaded.land : null;
    }

    /** Bilinear terrain height at a TES point over loaded lands; null when no land covers it. */
    public static Double terrainHeightAt(Services services, double tesX, double tesY) {
        LandRecord land = landAt(loadedCell(services), tesX, tesY);
        if (land == null) {
            return null;
        }
        double fx = (tesX - land.gridX * 8192.0) / 128.0;
        double fy = (tesY - land.gridY * 8192.0) / 128.0;
        fx = Math.max(0, Math.min(63.999, fx));
        fy = Math.max(0, Math.min(63.999, fy));
        int x0 = (int) fx;
        int y0 = (int) fy;
        double tx = fx - x0;
        double ty = fy - y0;
        double h00 = land.height(x0, y0);
        double h10 = land.height(x0 + 1, y0);
        double h01 = land.height(x0, y0 + 1);
        double h11 = land.height(x0 + 1, y0 + 1);
        return h00 * (1 - tx) * (1 - ty) + h10 * tx * (1 - ty) + h01 * (1 - tx) * ty + h11 * tx * ty;
    }

    // OpenMW landbindings.cpp:78-88 @ f4bec41 (core.land getHeightAt/getTextureAt).
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> landInstaller(Services services) {
        return api -> {
            api.function("getHeightAt", args -> {
                double[] pos = NearbyBindings.vec(args, 1);
                Double height = terrainHeightAt(services, pos[0], pos[1]);
                return height == null ? null : ObjectBindings.vec(new double[]{pos[0], pos[1], height});
            });
            api.function("getTextureAt", args -> {
                double[] pos = NearbyBindings.vec(args, 1);
                LandRecord land = landAt(loadedCell(services), pos[0], pos[1]);
                if (land == null) {
                    return null;
                }
                int tx = Math.max(0, Math.min(15, (int) ((pos[0] - land.gridX * 8192.0) / 512.0)));
                int ty = Math.max(0, Math.min(15, (int) ((pos[1] - land.gridY * 8192.0) / 512.0)));
                int index = land.texture(tx, ty);
                EsmFile esm = esmOf(services);
                String texture = esm == null ? "" : esm.landTextures.getOrDefault(index, "");
                Map<String, Object> record = new LinkedHashMap<>();
                record.put("id", texture);
                record.put("index", (long) index);
                return record;
            });
        };
    }

    private static Map<String, Object> weatherMap(ClearCycle cycle, int index) {
        io.github.jvmmw.render.WeatherTable.Row row = cycle.weatherTable().row(index);
        Map<String, Object> map = new LinkedHashMap<>();
        String name = io.github.jvmmw.render.WeatherState.NAMES[index];
        map.put("name", name);
        map.put("scriptId", (long) index);
        map.put("recordId", name.toLowerCase(Locale.ROOT));
        map.put("id", (long) index);
        map.put("windSpeed", (double) row.windSpeed);
        map.put("cloudsMaximumPercent", (double) row.cloudsMax * 100.0);
        map.put("glareView", (double) row.glareView);
        map.put("isStorm", row.usingPrecip);
        map.put("rainDiameter", (double) row.rainDiameter);
        map.put("rainThreshold", (double) row.rainThreshold);
        map.put("rainMaxHeight", (double) row.rainMaxHeight);
        map.put("rainMinHeight", (double) row.rainMinHeight);
        map.put("rainEntranceSpeed", (double) row.rainEntranceSpeed);
        map.put("rainMaxRaindrops", (long) row.maxRaindrops);
        map.put("thunderSoundID", List.of(row.thunderSoundIds));
        map.put("landFogDepth", Map.of("day", (double) row.fogDepthDay, "night", (double) row.fogDepthNight));
        map.put("distantLandFogFactor", 0.0);
        map.put("distantLandFogOffset", 0.0);
        map.put("stormDirection", List.of(0.0, 0.0, 0.0));
        return map;
    }

    private static int weatherIndexOf(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof Map<?, ?> map) {
            Object id = map.get("id");
            if (id instanceof Number number) {
                return number.intValue();
            }
            Object scriptId = map.get("scriptId");
            if (scriptId instanceof Number number) {
                return number.intValue();
            }
            Object name = map.get("name");
            if (name instanceof String text) {
                return weatherIndexOf(text);
            }
            return -1;
        }
        if (value instanceof String text) {
            for (int i = 0; i < io.github.jvmmw.render.WeatherState.NAMES.length; i++) {
                if (io.github.jvmmw.render.WeatherState.NAMES[i].equalsIgnoreCase(text)) {
                    return i;
                }
            }
        }
        return -1;
    }

    // OpenMW weatherbindings.cpp:236-275 @ f4bec41 (core.weather).
    // DIFFERS: records are name-keyed data maps plus a record() getter;
    // sun getters approximate from the live cycle state.
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> weatherInstaller(
            Services services, ClearCycle cycle) {
        return api -> {
            api.function("changeWeather", args -> {
                int index = weatherIndexOf(args.value(2));
                if (index >= 0 && cycle != null) {
                    String region = loadedCell(services) == null ? "" : loadedCell(services).region;
                    cycle.changeWeather(args.string(1).isEmpty() ? region : args.string(1), index);
                }
                return null;
            });
            api.table("records", table -> {
                table.function("record", args -> {
                    int index = weatherIndexOf(args.value(1));
                    return index < 0 || cycle == null ? null : weatherMap(cycle, index);
                });
                if (cycle != null) {
                    for (int i = 0; i < io.github.jvmmw.render.WeatherState.WEATHER_COUNT; i++) {
                        String name = io.github.jvmmw.render.WeatherState.NAMES[i];
                        table.entry(name, weatherMap(cycle, i));
                        table.entry(name.toLowerCase(Locale.ROOT), weatherMap(cycle, i));
                    }
                }
            });
            api.function("getCurrent", args -> cycle == null ? null : weatherMap(cycle, cycle.weather().current()));
            api.function("getNext", args -> cycle == null ? null : weatherMap(cycle, cycle.weather().next()));
            api.function("getTransition", args -> cycle == null ? null
                    : (double) cycle.weather().blendFactor());
            api.function("getCurrentSunLightDirection", args -> {
                if (cycle == null) {
                    return null;
                }
                double x = cycle.sunPosTes[0];
                double y = cycle.sunPosTes[1];
                double z = cycle.sunPosTes[2];
                double len = Math.sqrt(x * x + y * y + z * z);
                if (len < 1e-6) {
                    return List.of(0.0, 0.0, 1.0, (double) cycle.sunVis);
                }
                return List.of(x / len, y / len, z / len, (double) cycle.sunVis);
            });
            api.function("getCurrentSunVisibility", args -> cycle == null ? null : (double) cycle.sunVis);
            api.function("getCurrentSunPercentage", args -> {
                if (cycle == null) {
                    return null;
                }
                return (double) cycle.weatherTable().row(cycle.weather().current()).glareView;
            });
            api.function("getCurrentWindSpeed", args -> cycle == null ? null
                    : (double) cycle.weather().windSpeed());
            api.function("getCurrentStormDirection", args -> List.of(0.0, 0.0, 0.0));
        };
    }

    private static String attributeId(int index) {
        String[] names = PlayerStats.ATTRIBUTE_NAMES;
        return index >= 0 && index < names.length
                ? names[index].toLowerCase(Locale.ROOT) : "";
    }

    private static String skillId(int index) {
        String[] names = PlayerStats.SKILL_NAMES;
        if (index < 0 || index >= names.length) {
            return "";
        }
        return names[index].toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "");
    }

    private static Map<String, Object> namedRecord(String id, String name) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("name", name);
        return map;
    }

    // OpenMW factionbindings.cpp:47-120 @ f4bec41 (core.factions store).
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> factionsInstaller(Services services) {
        return api -> {
            EsmFile esm = esmOf(services);
            api.function("record", args -> {
                if (esm == null) {
                    return null;
                }
                io.github.jvmmw.esm.EsmFaction faction = esm.factions.get(args.string(1).toLowerCase(Locale.ROOT));
                return faction == null ? null : factionMap(faction);
            });
            // No eager entry() per faction: install runs per script
            // load. record(id) above is the per-id access (DIFFERS for
            // direct indexing/iteration, as with dialogue stores).
        };
    }

    private static Map<String, Object> factionMap(io.github.jvmmw.esm.EsmFaction faction) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", faction.id);
        map.put("name", faction.name);
        map.put("hidden", faction.hidden);
        map.put("attributes", List.of(
                namedRecord(attributeId(faction.attributes[0]), attributeName(faction.attributes[0])),
                namedRecord(attributeId(faction.attributes[1]), attributeName(faction.attributes[1]))));
        List<Object> skills = new ArrayList<>();
        for (int skill : faction.skills) {
            if (skill >= 0) {
                skills.add(namedRecord(skillId(skill), skillName(skill)));
            }
        }
        map.put("skills", skills);
        List<Object> ranks = new ArrayList<>();
        for (int i = 0; i < faction.ranks.length; i++) {
            String rankName = faction.ranks[i];
            if (rankName == null || rankName.isEmpty()) {
                break;
            }
            io.github.jvmmw.esm.EsmFaction.RankData data = faction.rankData[i];
            Map<String, Object> rank = new LinkedHashMap<>();
            rank.put("name", rankName);
            if (data != null) {
                rank.put("primarySkillValue", (long) data.primarySkill);
                rank.put("favouredSkillValue", (long) data.favouredSkill);
                rank.put("factionReputation", (long) data.factReputation);
                rank.put("factionReaction", (long) data.factReputation);
                rank.put("attributeValues", List.of((long) data.attribute1, (long) data.attribute2));
            }
            ranks.add(rank);
        }
        map.put("ranks", ranks);
        Map<String, Object> reactions = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : faction.reactions.entrySet()) {
            reactions.put(entry.getKey(), (long) entry.getValue());
        }
        map.put("reactions", reactions);
        return map;
    }

    private static String attributeName(int index) {
        String[] names = PlayerStats.ATTRIBUTE_NAMES;
        return index >= 0 && index < names.length ? names[index] : "";
    }

    private static String skillName(int index) {
        String[] names = PlayerStats.SKILL_NAMES;
        return index >= 0 && index < names.length ? names[index] : "";
    }

    // OpenMW regionbindings.cpp:25-70 @ f4bec41 (core.regions store).
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> regionsInstaller(Services services) {
        return api -> {
            EsmFile esm = esmOf(services);
            api.function("record", args -> {
                if (esm == null) {
                    return null;
                }
                io.github.jvmmw.esm.RegionData region = esm.regions.get(args.string(1).toLowerCase(Locale.ROOT));
                return region == null ? null : regionMap(region);
            });
            // No eager entry() per region (see factionsInstaller).
        };
    }

    private static Map<String, Object> regionMap(io.github.jvmmw.esm.RegionData region) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", region.id);
        map.put("name", region.name);
        map.put("sleepList", region.sleepList == null ? "" : region.sleepList);
        List<Object> probabilities = new ArrayList<>();
        for (int i = 0; i < region.chances.length; i++) {
            if (region.chances[i] > 0) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("weatherIndex", (long) i);
                entry.put("chance", (long) region.chances[i]);
                probabilities.add(entry);
            }
        }
        map.put("weatherProbabilities", probabilities);
        return map;
    }

    private static Map<String, Object> dialInfoMap(io.github.jvmmw.esm.EsmDialInfo info) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", info.id);
        map.put("prevId", info.prev);
        map.put("nextId", info.next);
        map.put("response", info.response);
        map.put("resultScript", info.resultScript);
        map.put("sound", info.sound);
        map.put("actorName", info.actor);
        map.put("raceName", info.race);
        map.put("className", info.classId);
        map.put("factionName", info.faction);
        map.put("pcFactionName", info.pcFaction);
        map.put("cellName", info.cell);
        map.put("disposition", (long) info.disposition);
        map.put("rank", info.rank < 0 ? null : (long) info.rank + 1);
        map.put("gender", info.gender < 0 ? null : (long) info.gender);
        map.put("pcRank", info.pcRank < 0 ? null : (long) info.pcRank + 1);
        map.put("factionLess", info.factionLess);
        map.put("questStatus", (long) info.questStatus);
        List<Object> conditions = new ArrayList<>();
        for (io.github.jvmmw.esm.EsmDialCondition condition : info.conditions) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("type", conditionTypeName(condition.function));
            entry.put("comparison", (long) condition.comparison - '0');
            entry.put("value", (double) condition.value);
            entry.put("variable", condition.variable);
            entry.put("index", (long) condition.index);
            conditions.add(entry);
        }
        map.put("conditions", conditions);
        map.entrySet().removeIf(entry -> entry.getValue() == null);
        return map;
    }

    private static String conditionTypeName(int type) {
        String[] names = {"Faction", "PcFaction", "PcRank", "PcClass", "PcRace", "PcAttribute",
                "PcSkill", "PcLevel", "Reputation", "PcHealthPercent", "PcMagickaPercent",
                "PcFatiguePercent", "PcSex", "PcExpelled", "PcCommonRank", "PcFactionRank",
                "Journal", "Item", "DeathCount", "PcReputation", "Helendead", "NotCell",
                "DaysPassed", "Choice", "PlayerDistance", "PlayerCell", "Local", "Global",
                "Race", "Class", "Faction", "Cell", "Distance", "Target", "Level", "HealthPercent",
                "MagickaPercent", "FatiguePercent", "Sex", "Expelled", "CommonRank", "FactionRank",
                "Weather", "assistantRelated", "BodyPart"};
        return type >= 0 && type < names.length ? names[type] : "Unknown";
    }

    private static Map<String, Object> dialMap(io.github.jvmmw.esm.EsmDial dial) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", dial.id);
        map.put("type", (long) dial.type);
        List<Object> infos = new ArrayList<>();
        for (io.github.jvmmw.esm.EsmDialInfo info : dial.infos) {
            if (!info.deleted) {
                infos.add(dialInfoMap(info));
            }
        }
        map.put("infos", infos);
        return map;
    }

    // OpenMW dialoguebindings.cpp:378-400 @ f4bec41 (core.dialogue stores,
    // filtered by dialogue type: journal/topic/greeting/persuasion/voice).
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> dialogueInstaller(Services services) {
        return api -> {
            String[] stores = {"journal", "topics", "greetings", "persuasions", "voices"};
            int[] types = {io.github.jvmmw.esm.EsmDial.TYPE_JOURNAL, io.github.jvmmw.esm.EsmDial.TYPE_TOPIC,
                    io.github.jvmmw.esm.EsmDial.TYPE_GREETING, io.github.jvmmw.esm.EsmDial.TYPE_PERSUASION,
                    io.github.jvmmw.esm.EsmDial.TYPE_VOICE};
            EsmFile esm = esmOf(services);
            for (int s = 0; s < stores.length; s++) {
                final int dialType = types[s];
                String storeName = stores[s];
                api.table(storeName, table -> {
                    table.function("record", args -> {
                        if (esm == null) {
                            return null;
                        }
                        io.github.jvmmw.esm.EsmDial dial = esm.dials.get(args.string(1).toLowerCase(Locale.ROOT));
                        return dial == null || dial.type != dialType ? null : dialMap(dial);
                    });
                    // No eager entry() per dial: converting the whole dial
                    // database (TR/PC-sized load orders) into Lua tables on
                    // every script-env install hangs startup. record(id)
                    // above is the access mods use; direct store indexing
                    // and pair iteration stay unsupported (DIFFERS).
                });
            }
        };
    }

    // OpenMW soundbindings.cpp:211-280 @ f4bec41 (core.sound; 3D playback is
    // non-positional here, DIFFERS).
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> soundInstaller(Services services) {
        return api -> {
            api.function("isEnabled", args -> true);
            api.function("playSound3d", args -> {
                Map<String, Object> options = ObjectBindings.mapValue(args, 3);
                services.hooks().playSoundById(args.string(1),
                        (float) ObjectBindings.optDouble(options, "volume", 1.0),
                        (float) ObjectBindings.optDouble(options, "pitch", 1.0));
                return null;
            });
            api.function("playSoundFile3d", args -> {
                Map<String, Object> options = ObjectBindings.mapValue(args, 3);
                services.hooks().playSoundFile(args.string(1),
                        (float) ObjectBindings.optDouble(options, "volume", 1.0),
                        (float) ObjectBindings.optDouble(options, "pitch", 1.0));
                return null;
            });
            api.function("stopSound3d", args -> null);
            api.function("stopSoundFile3d", args -> null);
            api.function("isSoundPlaying", args -> false);
            api.function("isSoundFilePlaying", args -> false);
            api.function("say", args -> {
                services.hooks().say(args.string(2));
                return null;
            });
            api.function("stopSay", args -> {
                services.hooks().stopSay();
                return null;
            });
            api.function("isSayActive", args -> services.hooks().sayActive());
        };
    }

    // core.magic installer for CoreBindings seam: record stores + constants
    // (magicbindings.cpp:198-252 @ f4bec41), without the Actor table.
    public static Consumer<io.github.sosgames.engine.lua.LuaBindings> coreMagicInstaller(Services services) {
        MagicBindings.Callbacks magic = LuaServiceAdapters.magicCallbacks(esmOf(services), handle -> null);
        return api -> {
            api.table("RANGE", table -> {
                table.number("Self", 0);
                table.number("Touch", 1);
                table.number("Target", 2);
            });
            api.table("SPELL_TYPE", table -> {
                table.number("Spell", 0);
                table.number("Ability", 1);
                table.number("Blight", 2);
                table.number("Disease", 3);
                table.number("Curse", 4);
                table.number("Power", 5);
            });
            api.table("ENCHANTMENT_TYPE", table -> {
                table.number("CastOnce", 0);
                table.number("CastOnStrike", 1);
                table.number("CastOnUse", 2);
                table.number("ConstantEffect", 3);
            });
            api.table("EFFECT_TYPE", table -> {
                for (String[] pair : magic.effectTypes()) {
                    table.string(pair[0], pair[1]);
                }
            });
            api.table("spells", spells -> {
                spells.function("record", args -> magic.spellRecord(args.string(1)));
                spells.function("records", args -> magic.spellRecords());
            });
            api.table("enchantments", enchantments -> {
                enchantments.function("record", args -> magic.enchantmentRecord(args.string(1)));
                enchantments.function("records", args -> magic.enchantmentRecords());
            });
            api.table("effects", effects -> {
                effects.function("record", args -> magic.effectRecord(args.string(1)));
                effects.function("records", args -> magic.effectRecords());
            });
        };
    }

    // ------------------------------------------------------------ nearby

    // OpenMW nearbybindings.cpp:112-352 @ f4bec41. DIFFERS: castRay is a
    // terrain-heightfield + actor-sphere approximation (no Bullet query
    // surface here); findPath status collapses off-mesh detail.
    public static io.github.jvmmw.lua.NearbyBindings.Callbacks nearbyCallbacks(Services services) {
        Random rng = new Random();
        return new io.github.jvmmw.lua.NearbyBindings.Callbacks() {
            @Override
            public Map<String, Object> castRay(double[] from, double[] to, Map<String, Object> options) {
                return raycast(services, from, to, options, false);
            }

            @Override
            public Map<String, Object> castRenderingRay(double[] from, double[] to, Map<String, Object> options) {
                return raycast(services, from, to, options, true);
            }

            @Override
            public Map<String, Object> objectByFormId(String formId) {
                return formIdObject(services, formId);
            }

            @Override
            public List<Map<String, Object>> activators() {
                return refsOfType(services, "Activator");
            }

            @Override
            public List<Map<String, Object>> actors() {
                List<Map<String, Object>> out = new ArrayList<>();
                CellSceneBuilder builder = services.builder() == null ? null : services.builder().get();
                LuaHandleRegistry handles = services.handles();
                if (builder == null || handles == null) {
                    return out;
                }
                EsmFile.LoadedCell loaded = loadedCell(services);
                for (CellRef ref : builder.luaActorCellRefs()) {
                    out.add(handleEntry(services, handles.registerRef(ref), ref, loaded));
                }
                return out;
            }

            @Override
            public List<Map<String, Object>> containers() {
                return refsOfType(services, "Container");
            }

            @Override
            public List<Map<String, Object>> doors() {
                return refsOfType(services, "Door");
            }

            @Override
            public List<Map<String, Object>> items() {
                List<Map<String, Object>> out = new ArrayList<>();
                for (String type : List.of("Armor", "Book", "Clothing", "Ingredient", "Light",
                        "Miscellaneous", "Potion", "Weapon", "Apparatus", "Lockpick", "Probe", "Repair")) {
                    out.addAll(refsOfType(services, type));
                }
                return out;
            }

            @Override
            public List<Map<String, Object>> players() {
                LuaHandleRegistry handles = services.handles();
                if (handles == null) {
                    return List.of();
                }
                Map<String, Object> player = new LinkedHashMap<>();
                player.put(ObjectBindings.HANDLE_KEY, handles.playerHandle());
                player.put("recordId", "player");
                player.put("type", "Player");
                return List.of(player);
            }

            @Override
            public Map<String, Object> findPath(double[] from, double[] to, Map<String, Object> options) {
                List<float[]> path = navmeshFind(services, from, to);
                List<Object> points = new ArrayList<>();
                for (float[] point : path) {
                    points.add(List.of((double) point[0], (double) point[1], (double) point[2]));
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("path", points);
                result.put("status", path.isEmpty() ? 2L : 0L);
                return result;
            }

            @Override
            public double[] findRandomPointAroundCircle(double[] position, double maxRadius,
                    Map<String, Object> options) {
                for (int attempt = 0; attempt < 8; attempt++) {
                    double angle = rng.nextDouble() * Math.PI * 2;
                    double radius = Math.sqrt(rng.nextDouble()) * maxRadius;
                    double x = position[0] + Math.cos(angle) * radius;
                    double y = position[1] + Math.sin(angle) * radius;
                    Double height = terrainHeightAt(services, x, y);
                    if (height != null) {
                        return new double[]{x, y, height};
                    }
                }
                return null;
            }

            @Override
            public double[] castNavigationRay(double[] from, double[] to, Map<String, Object> options) {
                List<float[]> path = navmeshFind(services, from, to);
                if (path.size() < 2) {
                    return null;
                }
                float[] first = path.get(1);
                return new double[]{first[0], first[1], first[2]};
            }

            @Override
            public double[] findNearestNavMeshPosition(double[] position, Map<String, Object> options) {
                Double height = terrainHeightAt(services, position[0], position[1]);
                return height == null ? null : new double[]{position[0], position[1], height};
            }
        };
    }

    private static List<float[]> navmeshFind(Services services, double[] from, double[] to) {
        EsmFile.LoadedCell loaded = loadedCell(services);
        if (loaded == null || loaded.interior) {
            return List.of();
        }
        String world = io.github.jvmmw.render.NavmeshDb.worldspace(loaded);
        if (world == null || world.isEmpty()) {
            return List.of();
        }
        return NavmeshQuery.find(world,
                (float) from[0], (float) from[1], (float) from[2],
                (float) to[0], (float) to[1], (float) to[2]);
    }

    private static Map<String, Object> handleEntry(Services services, long handle, CellRef ref,
            EsmFile.LoadedCell loaded) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put(ObjectBindings.HANDLE_KEY, handle);
        entry.put("recordId", ref.refId);
        entry.put("type", LuaServiceAdapters.luaTypeName(ref, loaded, esmOf(services)));
        return entry;
    }

    private static List<Map<String, Object>> refsOfType(Services services, String type) {
        EsmFile.LoadedCell loaded = loadedCell(services);
        LuaHandleRegistry handles = services.handles();
        if (loaded == null || handles == null) {
            return List.of();
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (CellRef ref : loaded.refs) {
            if (ref.deleted) {
                continue;
            }
            if (type.equals(LuaServiceAdapters.luaTypeName(ref, loaded, esmOf(services)))) {
                out.add(handleEntry(services, handles.registerRef(ref), ref, loaded));
            }
        }
        return out;
    }

    // Sampled ray vs terrain heightfield + actor spheres + water plane.
    private static Map<String, Object> raycast(Services services, double[] from, double[] to,
            Map<String, Object> options, boolean rendering) {
        Map<String, Object> miss = NearbyBindings.miss();
        if (from == null || to == null || from.length < 3 || to.length < 3) {
            return miss;
        }
        double dx = to[0] - from[0];
        double dy = to[1] - from[1];
        double dz = to[2] - from[2];
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-6) {
            return miss;
        }
        int collisionType = options == null || !(options.get("collisionType") instanceof Number number)
                ? 1 | 8 | 4 | 2 : number.intValue();
        boolean includeTerrain = (collisionType & 8) != 0 || rendering;
        boolean includeActors = (collisionType & 4) != 0 && !rendering;
        boolean includeWater = (collisionType & 32) != 0;
        Set<Long> ignored = new LinkedHashSet<>();
        if (options != null && options.get("ignoreObjects") instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map && map.get(ObjectBindings.HANDLE_KEY) instanceof Number handle) {
                    ignored.add(handle.longValue());
                }
            }
        }
        double bestT = Double.POSITIVE_INFINITY;
        double[] bestPos = null;
        double[] bestNormal = null;
        Object bestObject = null;
        double steps = Math.max(8, Math.min(512, length / 16.0));
        for (int i = 1; i <= steps; i++) {
            double t = i / steps;
            double x = from[0] + dx * t;
            double y = from[1] + dy * t;
            double z = from[2] + dz * t;
            if (includeTerrain) {
                Double height = terrainHeightAt(services, x, y);
                if (height != null && z <= height && t < bestT) {
                    bestT = t;
                    bestPos = new double[]{x, y, height};
                    bestNormal = new double[]{0, 0, 1};
                    bestObject = null;
                    break;
                }
            }
            if (includeWater) {
                double waterY = waterLevelTes(loadedCell(services));
                if (waterY > -1e17 && (from[2] - waterY) * (z - waterY) < 0 && t < bestT) {
                    double tw = (waterY - from[2]) / dz;
                    bestT = tw;
                    bestPos = new double[]{from[0] + dx * tw, from[1] + dy * tw, waterY};
                    bestNormal = new double[]{0, 0, 1};
                    bestObject = null;
                }
            }
        }
        if (includeActors) {
            CellSceneBuilder builder = services.builder() == null ? null : services.builder().get();
            LuaHandleRegistry handles = services.handles();
            if (builder != null && handles != null) {
                for (CellRef ref : builder.luaActorCellRefs()) {
                    long handle = handles.registerRef(ref);
                    if (ignored.contains(handle)) {
                        continue;
                    }
                    float[] live = builder.luaActorPositionTes(ref);
                    double ax = live != null ? live[0] : ref.pos[0];
                    double ay = live != null ? live[1] : ref.pos[1];
                    double az = (live != null ? live[2] : ref.pos[2]) + 64;
                    double t = raySphere(from, dx, dy, dz, ax, ay, az, 48);
                    if (t >= 0 && t < bestT) {
                        bestT = t;
                        bestPos = new double[]{from[0] + dx * t, from[1] + dy * t, from[2] + dz * t};
                        bestNormal = new double[]{0, 0, 1};
                        bestObject = handleEntry(services, handle, ref, loadedCell(services));
                    }
                }
            }
        }
        if (bestPos == null) {
            return miss;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("hit", true);
        result.put("hitPos", ObjectBindings.vec(bestPos));
        result.put("hitNormal", ObjectBindings.vec(bestNormal));
        if (bestObject != null) {
            result.put("hitObject", bestObject);
        }
        return result;
    }

    private static double waterLevelTes(EsmFile.LoadedCell loaded) {
        return loaded != null && loaded.hasWater ? loaded.waterLevel : -1e18;
    }

    private static double raySphere(double[] from, double dx, double dy, double dz,
            double cx, double cy, double cz, double radius) {
        double ox = from[0] - cx;
        double oy = from[1] - cy;
        double oz = from[2] - cz;
        double b = ox * dx + oy * dy + oz * dz;
        double c = ox * ox + oy * oy + oz * oz - radius * radius;
        double disc = b * b - c * (dx * dx + dy * dy + dz * dz);
        if (disc < 0) {
            return -1;
        }
        double t = (-b - Math.sqrt(disc)) / (dx * dx + dy * dy + dz * dz);
        return t >= 0 && t <= 1 ? t : -1;
    }

    // ------------------------------------------------------------ types data

    // Built type-store maps, cached per loaded ESM. typesCallbacks ran
    // on every script-env install and rebuilt (then reconverted) every
    // class/race/birthsign record each time.
    private static final java.util.Map<EsmFile, java.util.Map<String, Map<String, Map<String, Object>>>>
            TYPES_STORE_CACHE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Map<EsmFile, Map<String, Object>> GMSTS_CACHE =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static Map<String, Map<String, Object>> cachedTypesStore(EsmFile esm, String store,
            java.util.function.Supplier<Map<String, Map<String, Object>>> build) {
        if (esm == null) {
            return build.get();
        }
        java.util.Map<String, Map<String, Map<String, Object>>> byStore = TYPES_STORE_CACHE
                .computeIfAbsent(esm, ignored -> new java.util.concurrent.ConcurrentHashMap<>());
        Map<String, Map<String, Object>> cached = byStore.get(store);
        if (cached == null) {
            cached = build.get();
            byStore.put(store, cached);
        }
        return cached;
    }

    // OpenMW classbindings/racebindings/birthsignbindings @ f4bec41 field shapes.
    public static io.github.jvmmw.lua.TypesBindings.Callbacks typesCallbacks(Services services) {
        return new io.github.jvmmw.lua.TypesBindings.Callbacks() {
            @Override
            public Map<String, Map<String, Object>> npcClasses() {
                return cachedTypesStore(esmOf(services), "npcClasses", () -> {
                EsmFile esm = esmOf(services);
                Map<String, Map<String, Object>> out = new LinkedHashMap<>();
                if (esm == null) {
                    return out;
                }
                for (io.github.jvmmw.esm.EsmClass record : esm.classes.values()) {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", record.id);
                    map.put("name", record.displayName);
                    map.put("description", record.description);
                    List<Object> attributes = new ArrayList<>();
                    for (int attribute : record.favoredAttributes) {
                        attributes.add(namedRecord(attributeId(attribute), attributeName(attribute)));
                    }
                    map.put("attributes", attributes);
                    List<Object> major = new ArrayList<>();
                    List<Object> minor = new ArrayList<>();
                    for (int[] pair : record.skillPairs) {
                        minor.add(namedRecord(skillId(pair[0]), skillName(pair[0])));
                        major.add(namedRecord(skillId(pair[1]), skillName(pair[1])));
                    }
                    map.put("majorSkills", major);
                    map.put("minorSkills", minor);
                    map.put("specialization", specializationName(record.specialization));
                    map.put("isPlayable", record.isPlayable());
                    out.put(record.id, map);
                }
                return out;
                });
            }

            @Override
            public Map<String, Map<String, Object>> npcRaces() {
                return cachedTypesStore(esmOf(services), "npcRaces",
                        () -> races(esmOf(services), false));
            }

            @Override
            public Map<String, Map<String, Object>> creatureRaces() {
                return cachedTypesStore(esmOf(services), "creatureRaces",
                        () -> races(esmOf(services), true));
            }

            @Override
            public void sendPlayerMenuEvent(String eventName, Object eventData) {
                LuaGameHost host = services.luaHost();
                if (host != null) {
                    host.sendMenuEvent(eventName, eventData);
                }
            }

            @Override
            public boolean npcIsWerewolf(long handle) {
                Hooks hooks = services.hooks();
                return hooks != null && hooks.npcIsWerewolf(handle);
            }

            @Override
            public void npcSetWerewolf(long handle, boolean werewolf) {
                Hooks hooks = services.hooks();
                if (hooks != null) {
                    hooks.npcSetWerewolf(handle, werewolf);
                }
            }

            @Override
            public Map<String, Map<String, Object>> birthSigns() {
                return cachedTypesStore(esmOf(services), "birthSigns", () -> {
                EsmFile esm = esmOf(services);
                Map<String, Map<String, Object>> out = new LinkedHashMap<>();
                if (esm == null) {
                    return out;
                }
                for (io.github.jvmmw.esm.EsmBirthSign sign : esm.birthSigns.values()) {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", sign.id);
                    map.put("name", sign.name);
                    map.put("description", sign.description);
                    map.put("texture", "");
                    map.put("spells", spellList(esm, sign.powers));
                    out.put(sign.id, map);
                }
                return out;
                });
            }
        };
    }

    private static String specializationName(int specialization) {
        return switch (specialization) {
            case 0 -> "Combat";
            case 1 -> "Magic";
            case 2 -> "Stealth";
            default -> "";
        };
    }

    private static Map<String, Map<String, Object>> races(EsmFile esm, boolean creatures) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        if (esm == null) {
            return out;
        }
        for (io.github.jvmmw.esm.EsmRace record : esm.races.values()) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", record.id);
            map.put("name", record.displayName);
            map.put("description", record.description);
            map.put("spells", spellList(esm, record.powers));
            List<Object> skills = new ArrayList<>();
            for (int[] bonus : record.skillBonuses) {
                if (bonus[1] != 0) {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", skillId(bonus[0]));
                    entry.put("name", skillName(bonus[0]));
                    entry.put("value", (long) bonus[1]);
                    skills.add(entry);
                }
            }
            map.put("skills", skills);
            map.put("isPlayable", record.playable());
            map.put("height", Map.of("male", (double) record.maleHeight, "female", (double) record.femaleHeight));
            map.put("weight", Map.of("male", (double) record.maleWeight, "female", (double) record.femaleWeight));
            Map<String, Object> attributes = new LinkedHashMap<>();
            for (int i = 0; i < PlayerStats.ATTRIBUTE_NAMES.length; i++) {
                attributes.put(attributeId(i), Map.of(
                        "male", (long) record.attributeValue(i, true),
                        "female", (long) record.attributeValue(i, false)));
            }
            map.put("attributes", attributes);
            out.put(record.id, map);
        }
        return out;
    }

    private static List<Object> spellList(EsmFile esm, List<String> ids) {
        List<Object> out = new ArrayList<>();
        if (esm == null || ids == null) {
            return out;
        }
        for (String id : ids) {
            io.github.jvmmw.esm.EsmSpell spell = esm.spells.get(id.toLowerCase(Locale.ROOT));
            if (spell != null) {
                out.add(LuaServiceAdapters.spellMap(spell));
            } else {
                out.add(namedRecord(id, id));
            }
        }
        return out;
    }

    // ------------------------------------------------------------ content / ambient / camera / debug

    // OpenMW contentbindings.cpp:412-426 stores @ f4bec41 (read views, see ContentBindings).
    public static io.github.jvmmw.lua.ContentBindings.Callbacks contentCallbacks(Services services,
            Map<String, Object> fallbacks) {
        return new io.github.jvmmw.lua.ContentBindings.Callbacks() {
            @Override
            public Map<String, Object> record(String store, String id) {
                EsmFile esm = esmOf(services);
                if (esm == null || id == null) {
                    return null;
                }
                String key = id.toLowerCase(Locale.ROOT);
                return switch (store) {
                    case "spells" -> {
                        io.github.jvmmw.esm.EsmSpell spell = esm.spells.get(key);
                        yield spell == null ? null : LuaServiceAdapters.spellMap(spell);
                    }
                    case "enchantments" -> {
                        io.github.jvmmw.esm.EsmEnchantment enchantment = esm.enchants.get(key);
                        yield enchantment == null ? null : LuaServiceAdapters.enchantmentMap(enchantment);
                    }
                    case "magicEffects" -> {
                        io.github.jvmmw.esm.EsmMagicEffect effect = esm.magicEffects.get(key);
                        yield effect == null ? null : LuaServiceAdapters.effectMap(effect);
                    }
                    case "gameSettings" -> {
                        Object value = esm.gmsts.get(id);
                        if (value == null) {
                            value = esm.gmsts.get(key);
                        }
                        yield value == null ? null : Map.of("id", id, "value", value);
                    }
                    case "globals" -> esm.globals.containsKey(key)
                            ? Map.of("id", id, "value", (double) esm.globals.get(key)) : null;
                    default -> {
                        EsmObject object = esm.objects.get(key);
                        yield object == null ? null : objectMap(object);
                    }
                };
            }

            @Override
            public boolean has(String store, String id) {
                return record(store, id) != null;
            }

            @Override
            public Map<String, Object> fallbacks() {
                return fallbacks == null ? Map.of() : fallbacks;
            }

            @Override
            public Map<String, Object> gmsts() {
                EsmFile esm = esmOf(services);
                if (esm == null) {
                    return Map.of();
                }
                // Copied once per ESM: callers only read/convert it, and
                // a fresh copy per script-env install reconverted every
                // GMST on every attach.
                return GMSTS_CACHE.computeIfAbsent(esm,
                        ignored -> new LinkedHashMap<>(esm.gmsts));
            }
        };
    }

    private static Map<String, Object> objectMap(EsmObject object) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", object.id);
        map.put("name", object.name);
        map.put("model", object.model);
        return map;
    }

    // OpenMW soundbindings.cpp initAmbientPackage @ f4bec41.
    public static io.github.jvmmw.lua.AmbientBindings.Callbacks ambientCallbacks(Services services) {
        return new io.github.jvmmw.lua.AmbientBindings.Callbacks() {
            @Override
            public void playSound(String soundId, Map<String, Object> options) {
                services.hooks().playSoundById(soundId,
                        (float) ObjectBindings.optDouble(options, "volume", 1.0),
                        (float) ObjectBindings.optDouble(options, "pitch", 1.0));
            }

            @Override
            public void playSoundFile(String fileName, Map<String, Object> options) {
                services.hooks().playSoundFile(fileName,
                        (float) ObjectBindings.optDouble(options, "volume", 1.0),
                        (float) ObjectBindings.optDouble(options, "pitch", 1.0));
            }

            @Override
            public boolean isSoundPlaying(String soundId) {
                return false;
            }

            @Override
            public boolean isSoundFilePlaying(String fileName) {
                return false;
            }

            @Override
            public void streamMusic(String fileName, Map<String, Object> options) {
                services.hooks().streamMusic(fileName);
            }

            @Override
            public void say(String text, Map<String, Object> options) {
                services.hooks().say(text);
            }

            @Override
            public void stopSay() {
                services.hooks().stopSay();
            }

            @Override
            public boolean isSayActive() {
                return services.hooks().sayActive();
            }

            @Override
            public boolean isMusicPlaying() {
                return services.hooks().musicPlaying();
            }

            @Override
            public void stopMusic() {
                services.hooks().stopMusic();
            }
        };
    }

    // OpenMW camerabindings.cpp @ f4bec41 over the synced CameraState.
    public static io.github.jvmmw.lua.CameraBindings.Callbacks cameraCallbacks(Services services,
            CameraState state) {
        return new io.github.jvmmw.lua.CameraBindings.Callbacks() {
            private void apply() {
                services.hooks().applyCamera(state);
            }

            @Override public int mode() { return state.mode; }
            @Override public Integer queuedMode() { return state.queuedMode; }
            @Override public void setMode(int mode, boolean force) { state.mode = mode; apply(); }
            @Override public void allowCharacterDeferredRotation(boolean allow) { state.allowDeferredRotation = allow; }
            @Override public void showCrosshair(boolean show) { state.showCrosshair = show; }
            @Override public double[] trackedPosition() { return state.trackedPosition.clone(); }
            @Override public double[] position() { return state.position.clone(); }
            @Override public double pitch() { return state.pitch; }
            @Override public double yaw() { return state.yaw; }
            @Override public double roll() { return state.roll; }
            @Override public void setStaticPosition(double[] pos) {
                System.arraycopy(pos, 0, state.position, 0, Math.min(3, pos.length));
                apply();
            }
            @Override public void setPitch(double radians) { state.pitch = radians; apply(); }
            @Override public void setYaw(double radians) { state.yaw = radians; apply(); }
            @Override public void setRoll(double radians) { state.roll = radians; apply(); }
            @Override public void setExtraPitch(double radians) { state.extraPitch = radians; }
            @Override public void setExtraYaw(double radians) { state.extraYaw = radians; }
            @Override public void setExtraRoll(double radians) { state.extraRoll = radians; }
            @Override public void setProjectionOffset(double[] offset) {
                System.arraycopy(offset, 0, state.projectionOffset, 0, Math.min(3, offset.length));
                apply();
            }
            @Override public double extraPitch() { return state.extraPitch; }
            @Override public double extraYaw() { return state.extraYaw; }
            @Override public double extraRoll() { return state.extraRoll; }
            @Override public double[] projectionOffset() { return state.projectionOffset.clone(); }
            @Override public double thirdPersonDistance() { return state.thirdPersonDistance; }
            @Override public void setPreferredThirdPersonDistance(double distance) {
                state.preferredThirdPersonDistance = distance;
                apply();
            }
            @Override public double[] firstPersonOffset() { return state.firstPersonOffset.clone(); }
            @Override public void setFirstPersonOffset(double[] offset) {
                System.arraycopy(offset, 0, state.firstPersonOffset, 0, Math.min(3, offset.length));
            }
            @Override public double[] focalPreferredOffset() { return state.focalPreferredOffset.clone(); }
            @Override public void setFocalPreferredOffset(double[] offset) {
                System.arraycopy(offset, 0, state.focalPreferredOffset, 0, Math.min(2, offset.length));
            }
            @Override public double focalTransitionSpeed() { return state.focalTransitionSpeed; }
            @Override public void setFocalTransitionSpeed(double speed) { state.focalTransitionSpeed = speed; }
            @Override public void instantTransition() { }
            @Override public int collisionType() { return state.collisionType; }
            @Override public void setCollisionType(int collisionType) { state.collisionType = collisionType; }
            @Override public double baseFieldOfView() { return state.baseFieldOfView; }
            @Override public double fieldOfView() { return state.fieldOfView; }
            @Override public void setFieldOfView(double radians) { state.fieldOfView = radians; apply(); }
            @Override public double baseViewDistance() { return state.baseViewDistance; }
            @Override public double viewDistance() { return state.viewDistance; }
            @Override public void setViewDistance(double distance) { state.viewDistance = distance; apply(); }
            @Override public List<Double> viewTransform() { return List.of(); }

            @Override
            public double[] viewportToWorldVector(double x, double y) {
                double[] f = state.forward;
                double[] r = state.right;
                double[] u = state.up;
                return new double[]{
                        f[0] + r[0] * x + u[0] * y,
                        f[1] + r[1] * x + u[1] * y,
                        f[2] + r[2] * x + u[2] * y};
            }

            @Override
            public double[] worldToViewportVector(double[] pos) {
                double[] f = state.forward;
                double[] r = state.right;
                double[] u = state.up;
                double dx = pos[0] - state.position[0];
                double dy = pos[1] - state.position[1];
                double dz = pos[2] - state.position[2];
                double depth = dx * f[0] + dy * f[1] + dz * f[2];
                if (Math.abs(depth) < 1e-6) {
                    return new double[]{0, 0};
                }
                return new double[]{
                        (dx * r[0] + dy * r[1] + dz * r[2]) / depth,
                        (dx * u[0] + dy * u[1] + dz * u[2]) / depth};
            }
        };
    }

    // OpenMW debugbindings.cpp @ f4bec41.
    public static io.github.jvmmw.lua.DebugBindings.Callbacks debugCallbacks(Services services) {
        return new io.github.jvmmw.lua.DebugBindings.Callbacks() {
            @Override public void toggleRenderMode(int mode) { services.hooks().toggleRenderMode(mode); }
            @Override public void toggleGodMode() { services.hooks().toggleGodMode(); }
            @Override public boolean isGodMode() { return services.hooks().godMode(); }
            @Override public void toggleAI() { services.hooks().toggleAi(); }
            @Override public boolean isAIEnabled() { return services.hooks().aiEnabled(); }
            @Override public void toggleCollision() { services.hooks().toggleCollision(); }
            @Override public boolean isCollisionEnabled() { return services.hooks().collisionEnabled(); }
            @Override public void toggleMWScript() { services.hooks().toggleMwScript(); }
            @Override public boolean isMWScriptEnabled() { return services.hooks().mwScriptEnabled(); }
            @Override public void reloadLua() { services.hooks().reloadLua(); }
            @Override public void setNavMeshRenderMode(int mode) { services.hooks().setNavMeshRenderMode(mode); }
            @Override public void triggerShaderReload() { services.hooks().triggerShaderReload(); }
            @Override public void setShaderHotReloadEnabled(boolean enabled) {
                services.hooks().setShaderHotReloadEnabled(enabled);
            }
        };
    }

    // ------------------------------------------------------------ animation / input

    // OpenMW animationbindings.cpp @ f4bec41 (playback control DIFFERS: no-ops).
    public static AnimationBindings.Callbacks animationCallbacks(Services services) {
        return new AnimationBindings.Callbacks() {
            private CellRef refOf(long handle) {
                LuaHandleRegistry handles = services.handles();
                return handles == null ? null : handles.refOf(handle);
            }

            private CellSceneBuilder builder() {
                return services.builder() == null ? null : services.builder().get();
            }

            @Override
            public boolean hasAnimation(long handle) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                return builder != null && ref != null
                        && (builder.luaActorHasAnimationGroup(ref, "idle")
                        || builder.luaActorCurrentGroup(ref) != null);
            }

            @Override
            public boolean isEnabled(long handle) {
                CellRef ref = refOf(handle);
                return ref != null && ref.enabled;
            }

            @Override
            public boolean hasGroup(long handle, String group) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                return builder != null && ref != null && builder.luaActorHasAnimationGroup(ref, group);
            }

            @Override
            public boolean isPlaying(long handle, String group) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                String current = builder == null || ref == null ? null : builder.luaActorCurrentGroup(ref);
                return current != null && current.equalsIgnoreCase(group);
            }

            @Override
            public double currentTime(long handle, String group) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                return builder == null || ref == null ? -1 : builder.luaActorAnimTime(ref, group);
            }

            @Override
            public double textKeyTime(long handle, String key) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                return builder == null || ref == null ? -1 : builder.luaActorTextKeyTime(ref, key);
            }

            @Override
            public String activeGroup(long handle, int boneGroup) {
                CellSceneBuilder builder = builder();
                CellRef ref = refOf(handle);
                String current = builder == null || ref == null ? null : builder.luaActorCurrentGroup(ref);
                return current == null ? "" : current;
            }
        };
    }

    // OpenMW inputbindings.cpp @ f4bec41 over libGDX input. DIFFERS: SDL
    // scancodes map to libGDX codes for common keys only; controllers read
    // neutral; script action callbacks are not installed (engine limit).
    public static InputBindings.Callbacks inputCallbacks(Services services) {
        Map<String, Map<String, Object>> actions = new LinkedHashMap<>();
        List<Map<String, Object>> triggers = new ArrayList<>();
        return new InputBindings.Callbacks() {
            @Override
            public List<Map<String, Object>> actions() {
                return new ArrayList<>(actions.values());
            }

            @Override
            public void registerAction(Map<String, Object> options) {
                if (options != null && options.get("key") != null) {
                    actions.put(String.valueOf(options.get("key")), options);
                }
            }

            @Override
            public List<Map<String, Object>> triggers() {
                return List.copyOf(triggers);
            }

            @Override
            public void registerTrigger(Map<String, Object> options) {
                if (options != null) {
                    triggers.add(options);
                }
            }

            @Override
            public boolean isIdle() {
                return Gdx.input.getDeltaX() == 0 && Gdx.input.getDeltaY() == 0
                        && !Gdx.input.isButtonPressed(Input.Buttons.LEFT);
            }

            @Override
            public boolean isKeyDown(int scancode) {
                int code = sdlToLibGdx(scancode);
                return code >= 0 && Gdx.input.isKeyPressed(code);
            }

            @Override
            public int modifiers() {
                int mod = 0;
                if (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT)) {
                    mod |= InputBindings.KMOD_SHIFT;
                }
                if (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT)) {
                    mod |= InputBindings.KMOD_CTRL;
                }
                if (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT)) {
                    mod |= InputBindings.KMOD_ALT;
                }
                return mod;
            }

            @Override
            public boolean isMouseButtonPressed(int button) {
                int libGdx = switch (button) {
                    case 1 -> Input.Buttons.LEFT;
                    case 2 -> Input.Buttons.MIDDLE;
                    case 3 -> Input.Buttons.RIGHT;
                    default -> -1;
                };
                return libGdx >= 0 && Gdx.input.isButtonPressed(libGdx);
            }

            @Override
            public double mouseMoveX() {
                return Gdx.input.getDeltaX();
            }

            @Override
            public double mouseMoveY() {
                return -Gdx.input.getDeltaY();
            }

            @Override
            public boolean getControlSwitch(String key) {
                return services.controlSwitches().get(key);
            }

            @Override
            public void setControlSwitch(String key, boolean value) {
                services.controlSwitches().set(key, value);
            }
        };
    }

    // Common SDL HID scancodes -> libGDX (Android) keycodes; -1 when unmapped.
    static int sdlToLibGdx(int scancode) {
        if (scancode >= 4 && scancode <= 29) {
            return Input.Keys.A + (scancode - 4);
        }
        if (scancode >= 30 && scancode <= 38) {
            return Input.Keys.NUM_1 + (scancode - 30);
        }
        return switch (scancode) {
            case 39 -> Input.Keys.NUM_0;
            case 40 -> Input.Keys.ENTER;
            case 41 -> Input.Keys.ESCAPE;
            case 42 -> Input.Keys.DEL;
            case 43 -> Input.Keys.TAB;
            case 44 -> Input.Keys.SPACE;
            case 45 -> Input.Keys.MINUS;
            case 46 -> Input.Keys.EQUALS;
            case 47 -> Input.Keys.LEFT_BRACKET;
            case 48 -> Input.Keys.RIGHT_BRACKET;
            case 49 -> Input.Keys.BACKSLASH;
            case 51 -> Input.Keys.SEMICOLON;
            case 52 -> Input.Keys.APOSTROPHE;
            case 53 -> Input.Keys.GRAVE;
            case 54 -> Input.Keys.COMMA;
            case 55 -> Input.Keys.PERIOD;
            case 56 -> Input.Keys.SLASH;
            case 74 -> Input.Keys.FORWARD_DEL;
            case 75 -> Input.Keys.PAGE_UP;
            case 76 -> Input.Keys.PAGE_DOWN;
            case 77 -> Input.Keys.END;
            case 78 -> Input.Keys.HOME;
            case 79 -> Input.Keys.RIGHT;
            case 80 -> Input.Keys.LEFT;
            case 81 -> Input.Keys.DOWN;
            case 82 -> Input.Keys.UP;
            case 224 -> Input.Keys.CONTROL_LEFT;
            case 225 -> Input.Keys.SHIFT_LEFT;
            case 226 -> Input.Keys.ALT_LEFT;
            case 228 -> Input.Keys.CONTROL_RIGHT;
            case 229 -> Input.Keys.SHIFT_RIGHT;
            case 230 -> Input.Keys.ALT_RIGHT;
            default -> -1;
        };
    }
}
