/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import io.github.jvmmw.actor.AiSteering;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Transformation opcodes (apps/openmw/mwscript/transformationextensions.cpp:36-863 @ f4bec41)
 * and their compiler keywords (components/compiler/extensions0.cpp:512-540 @ f4bec41).
 * Opcode ids are components/compiler/opcodes.hpp:503-547 @ f4bec41.
 *
 * <p>World/world-model/mechanics services with no Java source yet sit behind
 * {@link Callbacks} (default no-op/false/""); wiring replaces that one install call.
 * References travel as ref-id strings ("" = empty Ptr); positions/rotations travel as
 * float[3] (x,y,z), quaternions as float[4] (x,y,z,w, osg::Quat order). The opcode-side
 * axis branching, degree/minute conversion and distance math stay literal here.
 */
public final class TransformationExtensions {

    // OpenMW components/compiler/opcodes.hpp:505-546 @ f4bec41
    public static final int OPCODE_SET_SCALE = 0x2000164;
    public static final int OPCODE_SET_SCALE_EXPLICIT = 0x2000165;
    public static final int OPCODE_SET_ANGLE = 0x2000166;
    public static final int OPCODE_SET_ANGLE_EXPLICIT = 0x2000167;
    public static final int OPCODE_GET_SCALE = 0x2000168;
    public static final int OPCODE_GET_SCALE_EXPLICIT = 0x2000169;
    public static final int OPCODE_GET_ANGLE = 0x200016a;
    public static final int OPCODE_GET_ANGLE_EXPLICIT = 0x200016b;
    public static final int OPCODE_GET_POS = 0x2000190;
    public static final int OPCODE_GET_POS_EXPLICIT = 0x2000191;
    public static final int OPCODE_SET_POS = 0x2000192;
    public static final int OPCODE_SET_POS_EXPLICIT = 0x2000193;
    public static final int OPCODE_GET_STARTING_POS = 0x2000194;
    public static final int OPCODE_GET_STARTING_POS_EXPLICIT = 0x2000195;
    public static final int OPCODE_GET_STARTING_ANGLE = 0x2000210;
    public static final int OPCODE_GET_STARTING_ANGLE_EXPLICIT = 0x2000211;
    public static final int OPCODE_POSITION = 0x2000196;
    public static final int OPCODE_POSITION_EXPLICIT = 0x2000197;
    public static final int OPCODE_POSITION_CELL = 0x2000198;
    public static final int OPCODE_POSITION_CELL_EXPLICIT = 0x2000199;
    public static final int OPCODE_PLACE_ITEM_CELL = 0x200019a;
    public static final int OPCODE_PLACE_ITEM = 0x200019b;
    public static final int OPCODE_PLACE_AT_PC = 0x200019c;
    public static final int OPCODE_PLACE_AT_ME = 0x200019d;
    public static final int OPCODE_PLACE_AT_ME_EXPLICIT = 0x200019e;
    public static final int OPCODE_MOD_SCALE = 0x20001e3;
    public static final int OPCODE_MOD_SCALE_EXPLICIT = 0x20001e4;
    public static final int OPCODE_ROTATE = 0x20001ff;
    public static final int OPCODE_ROTATE_EXPLICIT = 0x2000200;
    public static final int OPCODE_ROTATE_WORLD = 0x2000201;
    public static final int OPCODE_ROTATE_WORLD_EXPLICIT = 0x2000202;
    public static final int OPCODE_SET_AT_START = 0x2000203;
    public static final int OPCODE_SET_AT_START_EXPLICIT = 0x2000204;
    public static final int OPCODE_MOVE = 0x2000206;
    public static final int OPCODE_MOVE_EXPLICIT = 0x2000207;
    public static final int OPCODE_MOVE_WORLD = 0x2000208;
    public static final int OPCODE_MOVE_WORLD_EXPLICIT = 0x2000209;
    public static final int OPCODE_RESET_ACTORS = 0x20002f4;
    public static final int OPCODE_FIXME = 0x2000302;
    public static final int OPCODE_GET_DISTANCE = 0x200031e;
    public static final int OPCODE_GET_DISTANCE_EXPLICIT = 0x200031f;

    /** World/world-model/mechanics services (no Java source yet). */
    public interface Callbacks {
        default String getPlayerId() {
            return "player";
        }

        // transformationextensions.cpp:65,80: World::findContainer / searchPtr ("" = empty)
        default String findContainer(String id) {
            return "";
        }

        default String searchPtr(String id) {
            return "";
        }

        // transformationextensions.cpp:63: ptr.getContainerStore() non-null test
        default boolean hasContainerStore(String id) {
            return false;
        }

        // transformationextensions.cpp:72,83: RefId::toDebugString (Log/report error texts)
        default String refIdToDebugString(String id) {
            return id;
        }

        default void logError(String message) {
        }

        default void logWarning(String message) {
        }

        // transformationextensions.cpp:92-94,299,463,701,768: ptr.isInCell()
        default boolean isInCell(String id) {
            return false;
        }

        // transformationextensions.cpp:92-93: cell worldspace ids (null when not in a cell)
        default String worldspaceOf(String id) {
            return null;
        }

        // transformationextensions.cpp:99-100,166-168,240-242,271-273,305,357-359,645,690,750:
        // RefData current position/rotation and CellRef starting position/rotation.
        default float[] positionOf(String id) {
            return new float[3];
        }

        default float[] startingPositionOf(String id) {
            return new float[3];
        }

        default float[] rotationOf(String id) {
            return new float[3];
        }

        default float[] startingRotationOf(String id) {
            return new float[3];
        }

        // transformationextensions.cpp:133,149,626: CellRef::getScale / World::scaleObject
        default float scaleOf(String id) {
            return 1f;
        }

        default void scaleObject(String id, float scale) {
        }

        // transformationextensions.cpp:173-189,438,496,653,689,704: World::rotateObject
        // (inverseOrder = RotationFlag_inverseOrder XYZ-inverse order, else RotationFlag_none)
        default void rotateObject(String id, float[] rotation, boolean inverseOrder) {
        }

        // transformationextensions.cpp:139-140,750: PositionAttitudeTransform attitude quaternion
        default float[] attitudeOf(String id) {
            return new float[] {0f, 0f, 0f, 1f};
        }

        // transformationextensions.cpp:671,747: RefData::getBaseNode() non-null test
        default boolean hasBaseNode(String id) {
            return false;
        }

        // transformationextensions.cpp:689: World::rotateWorldObject
        default void rotateWorldObject(String id, float[] quaternion) {
        }

        // transformationextensions.cpp:39: World::getActorsStandingOn
        default List<String> getActorsStandingOn(String id) {
            return List.of();
        }

        // transformationextensions.cpp:41,337,756,791: World::moveObjectBy (returns the new ptr id)
        default String moveObjectBy(String id, float[] diff, boolean adjust) {
            return id;
        }

        // transformationextensions.cpp:428,481,485,709: World::moveObject variants (new ptr id)
        default String moveObjectToCell(String id, String cellHandle, float x, float y, float z) {
            return id;
        }

        default String moveObjectToExteriorCellAt(String id, float x, float y, float z) {
            return id;
        }

        default String moveObjectWithinCell(String id, float x, float y, float z) {
            return id;
        }

        default String moveObjectToPosition(String id, float[] position) {
            return id;
        }

        // transformationextensions.cpp:318,321-323,397,468: Class::isActor, player identity,
        // terrain clamp for SetPos z on exterior actors
        default boolean isActor(String id) {
            return false;
        }

        default boolean isPlayer(String id) {
            return false;
        }

        default boolean isCellExterior(String id) {
            return false;
        }

        default float terrainHeightAt(float[] position, String worldspaceId) {
            return -Float.MAX_VALUE;
        }

        // transformationextensions.cpp:398-400,469-471: CreatureStats/Player setTeleported(true)
        default void setTeleported(String id) {
        }

        default void setPlayerTeleported() {
        }

        // transformationextensions.cpp:402-406,422-424,480,522,568-575: WorldModel cell lookup
        // ("" = nullptr), exterior-cell handles for Position/PositionCell/PlaceItem.
        default String findCell(String cellId) {
            return "";
        }

        default boolean isExteriorCellHandle(String cellHandle) {
            return false;
        }

        default String worldspaceOfCell(String cellHandle) {
            return null;
        }

        default String exteriorCellHandle(float x, float y, String worldspaceId) {
            return "";
        }

        default String exteriorCellHandleDefault(float x, float y) {
            return "";
        }

        // transformationextensions.cpp:440-442,497-499,541,587: WorldScene::isCellActive,
        // Class::adjustPosition, LuaManager::objectTeleported
        default boolean isCellActive(String id) {
            return false;
        }

        default void adjustPosition(String id, boolean force) {
        }

        default void objectTeleported(String id) {
        }

        // transformationextensions.cpp:537-541,583-587: ManualRef + World::placeObject (placed id)
        default String placeItem(String itemId, String cellHandle, float[] position) {
            return itemId;
        }

        // transformationextensions.cpp:564-575: player cellStore for PlaceItem
        default boolean isPlayerInCell() {
            return false;
        }

        default boolean isPlayerCellExterior() {
            return false;
        }

        default String playerWorldspace() {
            return null;
        }

        default String playerCellHandle() {
            return "";
        }

        // transformationextensions.cpp:621-626: ManualRef creation + World::safePlaceObject
        default String createItem(String itemId) {
            return itemId;
        }

        default String safePlaceObject(String itemId, String actorId, int direction, float distance) {
            return itemId;
        }

        // transformationextensions.cpp:642,668,727,773: Environment::getFrameDuration
        default float getFrameDuration() {
            return 0f;
        }

        // transformationextensions.cpp:800,809: World::resetActors / fixPosition
        default void resetActors() {
        }

        default void fixPosition() {
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private TransformationExtensions() {
    }

    // OpenMW osg::RadiansToDegrees (osg/Math) @ f4bec41: rad * (180 / PI) in float.
    public static float radiansToDegrees(float radians) {
        return radians * (180f / (float) Math.PI);
    }

    // OpenMW osg::Quat arithmetic (components/sceneutil positionattitudetransform attitude)
    // @ f4bec41: quaternions travel as float[4] (x,y,z,w).
    public static float[] quatMultiply(float[] a, float[] b) {
        return new float[] {
            a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
            a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
            a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
            a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2],
        };
    }

    // osg::Quat(angle, -axis) as built at transformationextensions.cpp:679-684 @ f4bec41.
    public static float[] axisAngleQuat(char axis, float angle) {
        float half = angle / 2f;
        float s = (float) Math.sin(half);
        float[] quat = {0f, 0f, 0f, (float) Math.cos(half)};
        switch (axis) {
            case 'x':
                quat[0] = -s;
                break;
            case 'y':
                quat[1] = -s;
                break;
            default:
                quat[2] = -s;
                break;
        }
        return quat;
    }

    // q * v for osg::Quat q (x,y,z,w) and Vec3f v @ f4bec41.
    public static float[] quatRotateVec(float[] q, float[] v) {
        float tx = 2f * (q[1] * v[2] - q[2] * v[1]);
        float ty = 2f * (q[2] * v[0] - q[0] * v[2]);
        float tz = 2f * (q[0] * v[1] - q[1] * v[0]);
        return new float[] {
            v[0] + q[3] * tx + (q[1] * tz - q[2] * ty),
            v[1] + q[3] * ty + (q[2] * tx - q[0] * tz),
            v[2] + q[3] * tz + (q[0] * ty - q[1] * tx),
        };
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:36-42 @ f4bec41
    public static void moveStandingActors(String ptr, float[] diff, Callbacks callbacks) {
        for (String actor : callbacks.getActorsStandingOn(ptr)) {
            callbacks.moveObjectBy(actor, diff, false);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:44-109 @ f4bec41
    public static final class OpGetDistance implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetDistance(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            // R()(runtime, !R::implicit): explicit resolves (required), implicit may be empty.
            String from;
            if (explicit) {
                from = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                from = optionalImplicit(runtime);
            }
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (from.isEmpty()) {
                String error = "Missing implicit ref";
                runtime.getContext().report(error);
                callbacks.logError(error);
                runtime.push(0f);
                return;
            }
            if (callbacks.hasContainerStore(from)) { // is the object contained?
                String container = callbacks.findContainer(from);
                if (!container.isEmpty()) {
                    from = container;
                } else {
                    String error = "Failed to find the container of object " + callbacks.refIdToDebugString(from);
                    runtime.getContext().report(error);
                    callbacks.logError(error);
                    runtime.push(0f);
                    return;
                }
            }
            String to = callbacks.searchPtr(name);
            if (to.isEmpty()) {
                String error = "Failed to find an instance of object " + callbacks.refIdToDebugString(name);
                runtime.getContext().report(error);
                callbacks.logError(error);
                runtime.push(0f);
                return;
            }
            float distance;
            // If the objects are in different worldspaces, return a large value (just like vanilla)
            if (!callbacks.isInCell(to) || !callbacks.isInCell(from)
                || !java.util.Objects.equals(callbacks.worldspaceOf(to), callbacks.worldspaceOf(from))) {
                distance = Float.MAX_VALUE;
            } else {
                double[] diff = new double[3];
                float[] pos1 = callbacks.positionOf(to);
                float[] pos2 = callbacks.positionOf(from);
                for (int i = 0; i < 3; i++) {
                    diff[i] = pos1[i] - pos2[i];
                }
                distance = (float) Math.sqrt(diff[0] * diff[0] + diff[1] * diff[1] + diff[2] * diff[2]);
            }
            runtime.push(distance);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:111-124 @ f4bec41
    public static final class OpSetScale implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetScale(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float scale = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.scaleObject(ptr, scale);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:126-135 @ f4bec41
    public static final class OpGetScale implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetScale(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.scaleOf(ptr));
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:137-151 @ f4bec41
    public static final class OpModScale implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpModScale(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float scale = runtime.get(0).floatValue;
            runtime.pop();
            // add the parameter to the object's scale.
            callbacks.scaleObject(ptr, callbacks.scaleOf(ptr) + scale);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:153-191 @ f4bec41
    public static final class OpSetAngle implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetAngle(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float angle = AiSteering.degreesToRadians(runtime.get(0).floatValue);
            runtime.pop();
            float[] rot = callbacks.rotationOf(ptr);
            float ax = rot[0];
            float ay = rot[1];
            float az = rot[2];
            // XYZ axis use the inverse (XYZ) rotation order like vanilla SetAngle.
            // UVW axis use the standard (ZYX) rotation order like TESCS/OpenMW-CS and the rest of the game.
            if (axis.equals("x")) {
                callbacks.rotateObject(ptr, new float[] {angle, ay, az}, true);
            } else if (axis.equals("y")) {
                callbacks.rotateObject(ptr, new float[] {ax, angle, az}, true);
            } else if (axis.equals("z")) {
                callbacks.rotateObject(ptr, new float[] {ax, ay, angle}, true);
            } else if (axis.equals("u")) {
                callbacks.rotateObject(ptr, new float[] {angle, ay, az}, false);
            } else if (axis.equals("v")) {
                callbacks.rotateObject(ptr, new float[] {ax, angle, az}, false);
            } else if (axis.equals("w")) {
                callbacks.rotateObject(ptr, new float[] {ax, ay, angle}, false);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:193-222 @ f4bec41
    public static final class OpGetStartingAngle implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetStartingAngle(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float ret = 0f;
            if (!axis.isEmpty()) {
                float[] rot = callbacks.startingRotationOf(ptr);
                if (axis.charAt(0) == 'x') {
                    ret = radiansToDegrees(rot[0]);
                } else if (axis.charAt(0) == 'y') {
                    ret = radiansToDegrees(rot[1]);
                } else if (axis.charAt(0) == 'z') {
                    ret = radiansToDegrees(rot[2]);
                }
            }
            runtime.push(ret);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:224-253 @ f4bec41
    public static final class OpGetAngle implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetAngle(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float ret = 0f;
            if (!axis.isEmpty()) {
                float[] rot = callbacks.rotationOf(ptr);
                if (axis.charAt(0) == 'x') {
                    ret = radiansToDegrees(rot[0]);
                } else if (axis.charAt(0) == 'y') {
                    ret = radiansToDegrees(rot[1]);
                } else if (axis.charAt(0) == 'z') {
                    ret = radiansToDegrees(rot[2]);
                }
            }
            runtime.push(ret);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:255-284 @ f4bec41
    public static final class OpGetPos implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetPos(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float ret = 0f;
            if (!axis.isEmpty()) {
                float[] pos = callbacks.positionOf(ptr);
                if (axis.charAt(0) == 'x') {
                    ret = pos[0];
                } else if (axis.charAt(0) == 'y') {
                    ret = pos[1];
                } else if (axis.charAt(0) == 'z') {
                    ret = pos[2];
                }
            }
            runtime.push(ret);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:286-339 @ f4bec41
    public static final class OpSetPos implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetPos(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float pos = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isInCell(ptr)) {
                return;
            }
            // Note: SetPos does not skip weather transitions in vanilla engine, so we do not call
            // setTeleported(true) here.
            float[] curPos = callbacks.positionOf(ptr);
            float[] newPos = curPos.clone();
            if (axis.equals("x")) {
                newPos[0] = pos;
            } else if (axis.equals("y")) {
                newPos[1] = pos;
            } else if (axis.equals("z")) {
                // We should not place actors under ground
                if (callbacks.isActor(ptr)) {
                    float terrainHeight = -Float.MAX_VALUE;
                    if (callbacks.isCellExterior(ptr)) {
                        terrainHeight = callbacks.terrainHeightAt(curPos, callbacks.worldspaceOf(ptr));
                    }
                    if (pos < terrainHeight) {
                        pos = terrainHeight;
                    }
                }
                newPos[2] = pos;
            } else {
                return;
            }
            float[] diff = {newPos[0] - curPos[0], newPos[1] - curPos[1], newPos[2] - curPos[2]};
            String moved = callbacks.moveObjectBy(ptr, diff, true);
            updatePtr(runtime, ptr, moved);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:341-370 @ f4bec41
    public static final class OpGetStartingPos implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetStartingPos(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float ret = 0f;
            if (!axis.isEmpty()) {
                float[] pos = callbacks.startingPositionOf(ptr);
                if (axis.charAt(0) == 'x') {
                    ret = pos[0];
                } else if (axis.charAt(0) == 'y') {
                    ret = pos[1];
                } else if (axis.charAt(0) == 'z') {
                    ret = pos[2];
                }
            }
            runtime.push(ret);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:372-444 @ f4bec41
    public static final class OpPositionCell implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPositionCell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            float zRot = runtime.get(0).floatValue;
            runtime.pop();
            String cellID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (callbacks.hasContainerStore(ptr)) {
                return;
            }
            boolean isPlayer = callbacks.isPlayer(ptr);
            if (callbacks.isActor(ptr)) {
                callbacks.setTeleported(ptr);
            }
            if (isPlayer) {
                callbacks.setPlayerTeleported();
            }
            String store = callbacks.findCell(cellID);
            if (!store.isEmpty() && callbacks.isExteriorCellHandle(store)) {
                store = callbacks.exteriorCellHandle(x, y, callbacks.worldspaceOfCell(store));
            }
            if (store.isEmpty()) {
                // cell not found, move to exterior instead if moving the player (vanilla PositionCell
                // compatibility)
                String error = "PositionCell: unknown interior cell (" + cellID + ")";
                if (isPlayer) {
                    error += ", moving to exterior instead";
                }
                runtime.getContext().report(error);
                if (!isPlayer) {
                    callbacks.logError(error);
                    return;
                }
                callbacks.logWarning(error);
                store = callbacks.exteriorCellHandleDefault(x, y);
            }
            String base = ptr;
            String moved = callbacks.moveObjectToCell(ptr, store, x, y, z);
            updatePtr(runtime, base, moved);
            ptr = moved;
            float[] rot = callbacks.rotationOf(ptr);
            // Note that you must specify ZRot in minutes (1 degree = 60 minutes; north = 0, east = 5400, south
            // = 10800, west = 16200) except for when you position the player, then degrees must be used. See
            // "Morrowind Scripting for Dummies (9th Edition)" pages 50 and 54 for reference.
            if (!isPlayer) {
                zRot = zRot / 60.0f;
            }
            rot[2] = AiSteering.degreesToRadians(zRot);
            callbacks.rotateObject(ptr, rot, false);
            boolean cellActive = callbacks.isCellActive(ptr);
            callbacks.adjustPosition(ptr, isPlayer || !cellActive);
            callbacks.objectTeleported(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:446-501 @ f4bec41
    public static final class OpPosition implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPosition(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            float zRot = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isInCell(ptr)) {
                return;
            }
            boolean isPlayer = callbacks.isPlayer(ptr);
            if (callbacks.isActor(ptr)) {
                callbacks.setTeleported(ptr);
            }
            if (isPlayer) {
                callbacks.setPlayerTeleported();
            }
            // another morrowind oddity: player will be moved to the exterior cell at this location,
            // non-player actors will move within the cell they are in.
            String base = ptr;
            String moved;
            if (isPlayer) {
                moved = callbacks.moveObjectToExteriorCellAt(ptr, x, y, z);
            } else {
                moved = callbacks.moveObjectWithinCell(ptr, x, y, z);
            }
            updatePtr(runtime, base, moved);
            ptr = moved;
            float[] rot = callbacks.rotationOf(ptr);
            // Note that you must specify ZRot in minutes (1 degree = 60 minutes; north = 0, east = 5400, south =
            // 10800, west = 16200) except for when you position the player, then degrees must be used. See
            // "Morrowind Scripting for Dummies (9th Edition)" pages 50 and 54 for reference.
            if (!isPlayer) {
                zRot = zRot / 60.0f;
            }
            rot[2] = AiSteering.degreesToRadians(zRot);
            callbacks.rotateObject(ptr, rot, false);
            boolean cellActive = callbacks.isCellActive(ptr);
            callbacks.adjustPosition(ptr, isPlayer || !cellActive);
            callbacks.objectTeleported(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:503-543 @ f4bec41
    public static final class OpPlaceItemCell implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPlaceItemCell(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String itemID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String cellName = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            float zRotDegrees = runtime.get(0).floatValue;
            runtime.pop();
            String store = callbacks.findCell(cellName);
            if (store.isEmpty()) {
                String message = "unknown cell (" + cellName + ")";
                runtime.getContext().report(message);
                callbacks.logError(message);
                return;
            }
            float[] position = {x, y, z, 0f, 0f, AiSteering.degreesToRadians(zRotDegrees)};
            String placed = callbacks.placeItem(itemID, store, position);
            callbacks.adjustPosition(placed, true);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:545-589 @ f4bec41
    public static final class OpPlaceItem implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPlaceItem(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String itemID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float x = runtime.get(0).floatValue;
            runtime.pop();
            float y = runtime.get(0).floatValue;
            runtime.pop();
            float z = runtime.get(0).floatValue;
            runtime.pop();
            float zRotDegrees = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isPlayerInCell()) {
                throw new RuntimeException("player not in a cell");
            }
            String store;
            if (callbacks.isPlayerCellExterior()) {
                store = callbacks.exteriorCellHandle(x, y, callbacks.playerWorldspace());
            } else {
                store = callbacks.playerCellHandle();
            }
            float[] position = {x, y, z, 0f, 0f, AiSteering.degreesToRadians(zRotDegrees)};
            String placed = callbacks.placeItem(itemID, store, position);
            callbacks.adjustPosition(placed, true);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:591-629 @ f4bec41
    public static final class OpPlaceAt implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final boolean pc;
        private final Callbacks callbacks;

        public OpPlaceAt(boolean explicit, boolean pc, Callbacks callbacks) {
            this.explicit = explicit;
            this.pc = pc;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String actor = pc ? callbacks.getPlayerId() : target(runtime, explicit);
            String itemID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int count = runtime.get(0).intValue;
            runtime.pop();
            float distance = runtime.get(0).floatValue;
            runtime.pop();
            int direction = runtime.get(0).intValue;
            runtime.pop();
            if (direction < 0 || direction > 3) {
                throw new RuntimeException("invalid direction");
            }
            if (count < 0) {
                throw new RuntimeException("count must be non-negative");
            }
            if (!callbacks.isInCell(actor)) {
                throw new RuntimeException("actor is not in a cell");
            }
            for (int i = 0; i < count; i++) {
                // create item
                String item = callbacks.createItem(itemID);
                String ptr = callbacks.safePlaceObject(item, actor, direction, distance);
                callbacks.scaleObject(ptr, callbacks.scaleOf(actor));
            }
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:631-655 @ f4bec41
    public static final class OpRotate implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRotate(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float rotation = AiSteering.degreesToRadians(runtime.get(0).floatValue * callbacks.getFrameDuration());
            runtime.pop();
            float[] rot = callbacks.rotationOf(ptr);
            // Regardless of the axis argument, the player may only be rotated on Z
            if (axis.equals("z") || callbacks.isPlayer(ptr)) {
                rot[2] += rotation;
            } else if (axis.equals("x")) {
                rot[0] += rotation;
            } else if (axis.equals("y")) {
                rot[1] += rotation;
            }
            callbacks.rotateObject(ptr, rot, false);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:657-691 @ f4bec41
    public static final class OpRotateWorld implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRotateWorld(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float rotation = AiSteering.degreesToRadians(runtime.get(0).floatValue * callbacks.getFrameDuration());
            runtime.pop();
            if (!callbacks.hasBaseNode(ptr)) {
                return;
            }
            // We can rotate actors only around Z axis
            if (callbacks.isActor(ptr) && (axis.equals("x") || axis.equals("y"))) {
                return;
            }
            float[] rot;
            if (axis.equals("x")) {
                rot = axisAngleQuat('x', rotation);
            } else if (axis.equals("y")) {
                rot = axisAngleQuat('y', rotation);
            } else if (axis.equals("z")) {
                rot = axisAngleQuat('z', rotation);
            } else {
                return;
            }
            float[] attitude = callbacks.attitudeOf(ptr);
            callbacks.rotateWorldObject(ptr, quatMultiply(attitude, rot));
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:693-712 @ f4bec41
    public static final class OpSetAtStart implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetAtStart(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isInCell(ptr)) {
                return;
            }
            callbacks.rotateObject(ptr, callbacks.startingRotationOf(ptr), false);
            String moved = callbacks.moveObjectToPosition(ptr, callbacks.startingPositionOf(ptr));
            updatePtr(runtime, ptr, moved);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:714-758 @ f4bec41
    public static final class OpMove implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpMove(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isInCell(ptr)) {
                return;
            }
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float movement = runtime.get(0).floatValue * callbacks.getFrameDuration();
            runtime.pop();
            float[] posChange;
            if (axis.equals("x")) {
                posChange = new float[] {movement, 0f, 0f};
            } else if (axis.equals("y")) {
                posChange = new float[] {0f, movement, 0f};
            } else if (axis.equals("z")) {
                posChange = new float[] {0f, 0f, movement};
            } else {
                return;
            }
            // is it correct that disabled objects can't be Move-d?
            if (!callbacks.hasBaseNode(ptr)) {
                return;
            }
            float[] diff = quatRotateVec(callbacks.attitudeOf(ptr), posChange);
            // We should move actors, standing on moving object, too.
            // This approach can be used to create elevators.
            moveStandingActors(ptr, diff, callbacks);
            String moved = callbacks.moveObjectBy(ptr, diff, false);
            updatePtr(runtime, ptr, moved);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:760-793 @ f4bec41
    public static final class OpMoveWorld implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpMoveWorld(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isInCell(ptr)) {
                return;
            }
            String axis = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            float movement = runtime.get(0).floatValue * callbacks.getFrameDuration();
            runtime.pop();
            float[] diff = {0f, 0f, 0f};
            if (axis.equals("x")) {
                diff[0] = movement;
            } else if (axis.equals("y")) {
                diff[1] = movement;
            } else if (axis.equals("z")) {
                diff[2] = movement;
            } else {
                return;
            }
            // We should move actors, standing on moving object, too.
            // This approach can be used to create elevators.
            moveStandingActors(ptr, diff, callbacks);
            String moved = callbacks.moveObjectBy(ptr, diff, false);
            updatePtr(runtime, ptr, moved);
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:795-802 @ f4bec41
    public static final class OpResetActors implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpResetActors(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.resetActors();
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:804-811 @ f4bec41
    public static final class OpFixme implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFixme(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.fixPosition();
        }
    }

    // OpenMW apps/openmw/mwscript/transformationextensions.cpp:813-863 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_GET_DISTANCE, new OpGetDistance(false, callbacks));
        put5(segment5, OPCODE_GET_DISTANCE_EXPLICIT, new OpGetDistance(true, callbacks));
        put5(segment5, OPCODE_SET_SCALE, new OpSetScale(false, callbacks));
        put5(segment5, OPCODE_SET_SCALE_EXPLICIT, new OpSetScale(true, callbacks));
        put5(segment5, OPCODE_SET_ANGLE, new OpSetAngle(false, callbacks));
        put5(segment5, OPCODE_SET_ANGLE_EXPLICIT, new OpSetAngle(true, callbacks));
        put5(segment5, OPCODE_GET_SCALE, new OpGetScale(false, callbacks));
        put5(segment5, OPCODE_GET_SCALE_EXPLICIT, new OpGetScale(true, callbacks));
        put5(segment5, OPCODE_GET_ANGLE, new OpGetAngle(false, callbacks));
        put5(segment5, OPCODE_GET_ANGLE_EXPLICIT, new OpGetAngle(true, callbacks));
        put5(segment5, OPCODE_GET_POS, new OpGetPos(false, callbacks));
        put5(segment5, OPCODE_GET_POS_EXPLICIT, new OpGetPos(true, callbacks));
        put5(segment5, OPCODE_SET_POS, new OpSetPos(false, callbacks));
        put5(segment5, OPCODE_SET_POS_EXPLICIT, new OpSetPos(true, callbacks));
        put5(segment5, OPCODE_GET_STARTING_POS, new OpGetStartingPos(false, callbacks));
        put5(segment5, OPCODE_GET_STARTING_POS_EXPLICIT, new OpGetStartingPos(true, callbacks));
        put5(segment5, OPCODE_POSITION, new OpPosition(false, callbacks));
        put5(segment5, OPCODE_POSITION_EXPLICIT, new OpPosition(true, callbacks));
        put5(segment5, OPCODE_POSITION_CELL, new OpPositionCell(false, callbacks));
        put5(segment5, OPCODE_POSITION_CELL_EXPLICIT, new OpPositionCell(true, callbacks));
        put5(segment5, OPCODE_PLACE_ITEM_CELL, new OpPlaceItemCell(callbacks));
        put5(segment5, OPCODE_PLACE_ITEM, new OpPlaceItem(callbacks));
        put5(segment5, OPCODE_PLACE_AT_PC, new OpPlaceAt(false, true, callbacks));
        put5(segment5, OPCODE_PLACE_AT_ME, new OpPlaceAt(false, false, callbacks));
        put5(segment5, OPCODE_PLACE_AT_ME_EXPLICIT, new OpPlaceAt(true, false, callbacks));
        put5(segment5, OPCODE_MOD_SCALE, new OpModScale(false, callbacks));
        put5(segment5, OPCODE_MOD_SCALE_EXPLICIT, new OpModScale(true, callbacks));
        put5(segment5, OPCODE_ROTATE, new OpRotate(false, callbacks));
        put5(segment5, OPCODE_ROTATE_EXPLICIT, new OpRotate(true, callbacks));
        put5(segment5, OPCODE_ROTATE_WORLD, new OpRotateWorld(false, callbacks));
        put5(segment5, OPCODE_ROTATE_WORLD_EXPLICIT, new OpRotateWorld(true, callbacks));
        put5(segment5, OPCODE_SET_AT_START, new OpSetAtStart(false, callbacks));
        put5(segment5, OPCODE_SET_AT_START_EXPLICIT, new OpSetAtStart(true, callbacks));
        put5(segment5, OPCODE_MOVE, new OpMove(false, callbacks));
        put5(segment5, OPCODE_MOVE_EXPLICIT, new OpMove(true, callbacks));
        put5(segment5, OPCODE_MOVE_WORLD, new OpMoveWorld(false, callbacks));
        put5(segment5, OPCODE_MOVE_WORLD_EXPLICIT, new OpMoveWorld(true, callbacks));
        put5(segment5, OPCODE_GET_STARTING_ANGLE, new OpGetStartingAngle(false, callbacks));
        put5(segment5, OPCODE_GET_STARTING_ANGLE_EXPLICIT, new OpGetStartingAngle(true, callbacks));
        put5(segment5, OPCODE_RESET_ACTORS, new OpResetActors(callbacks));
        put5(segment5, OPCODE_FIXME, new OpFixme(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:512-540 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("getdistance", true, 'f', "c", OPCODE_GET_DISTANCE, OPCODE_GET_DISTANCE_EXPLICIT));
        keywords.add(new Keyword("setscale", false, '\0', "f", OPCODE_SET_SCALE, OPCODE_SET_SCALE_EXPLICIT));
        keywords.add(new Keyword("getscale", true, 'f', "", OPCODE_GET_SCALE, OPCODE_GET_SCALE_EXPLICIT));
        keywords.add(new Keyword("setangle", false, '\0', "cf", OPCODE_SET_ANGLE, OPCODE_SET_ANGLE_EXPLICIT));
        keywords.add(new Keyword("getangle", true, 'f', "c", OPCODE_GET_ANGLE, OPCODE_GET_ANGLE_EXPLICIT));
        keywords.add(new Keyword("setpos", false, '\0', "cf", OPCODE_SET_POS, OPCODE_SET_POS_EXPLICIT));
        keywords.add(new Keyword("getpos", true, 'f', "c", OPCODE_GET_POS, OPCODE_GET_POS_EXPLICIT));
        keywords.add(new Keyword("getstartingpos", true, 'f', "c", OPCODE_GET_STARTING_POS, OPCODE_GET_STARTING_POS_EXPLICIT));
        keywords.add(new Keyword("position", false, '\0', "ffffz", OPCODE_POSITION, OPCODE_POSITION_EXPLICIT));
        keywords.add(new Keyword("positioncell", false, '\0', "ffffczz", OPCODE_POSITION_CELL, OPCODE_POSITION_CELL_EXPLICIT));
        keywords.add(new Keyword("placeitemcell", false, '\0', "ccffffX", OPCODE_PLACE_ITEM_CELL, -1));
        keywords.add(new Keyword("placeitem", false, '\0', "cffffX", OPCODE_PLACE_ITEM, -1));
        keywords.add(new Keyword("placeatpc", false, '\0', "clflX", OPCODE_PLACE_AT_PC, -1));
        keywords.add(new Keyword("placeatme", false, '\0', "clflX", OPCODE_PLACE_AT_ME, OPCODE_PLACE_AT_ME_EXPLICIT));
        keywords.add(new Keyword("modscale", false, '\0', "f", OPCODE_MOD_SCALE, OPCODE_MOD_SCALE_EXPLICIT));
        keywords.add(new Keyword("rotate", false, '\0', "cf", OPCODE_ROTATE, OPCODE_ROTATE_EXPLICIT));
        keywords.add(new Keyword("rotateworld", false, '\0', "cf", OPCODE_ROTATE_WORLD, OPCODE_ROTATE_WORLD_EXPLICIT));
        keywords.add(new Keyword("setatstart", false, '\0', "", OPCODE_SET_AT_START, OPCODE_SET_AT_START_EXPLICIT));
        keywords.add(new Keyword("move", false, '\0', "cf", OPCODE_MOVE, OPCODE_MOVE_EXPLICIT));
        keywords.add(new Keyword("moveworld", false, '\0', "cf", OPCODE_MOVE_WORLD, OPCODE_MOVE_WORLD_EXPLICIT));
        keywords.add(new Keyword("getstartingangle", true, 'f', "c", OPCODE_GET_STARTING_ANGLE, OPCODE_GET_STARTING_ANGLE_EXPLICIT));
        keywords.add(new Keyword("resetactors", false, '\0', "", OPCODE_RESET_ACTORS, -1));
        keywords.add(new Keyword("fixme", false, '\0', "", OPCODE_FIXME, -1));
        keywords.add(new Keyword("ra", false, '\0', "", OPCODE_RESET_ACTORS, -1));
        return keywords;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    private static String optionalImplicit(MwRuntime runtime) {
        if (runtime.getContext() instanceof InterpreterContextImpl impl) {
            return impl.getReference(false) == null ? "" : runtime.getContext().getTarget();
        }
        return runtime.getContext().getTarget();
    }

    // InterpreterContext::updatePtr (interpretercontext.cpp:508-516 @ f4bec41) for id handles.
    private static void updatePtr(MwRuntime runtime, String base, String updated) {
        if (runtime.getContext() instanceof InterpreterContextImpl impl) {
            impl.updatePtr(base, updated);
        }
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
