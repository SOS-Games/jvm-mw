/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;

import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.LandRecord;

import java.util.ArrayList;
import java.util.List;

/**
 * E on a door. Plain doors swing open and shut; Bullet follows that pose
 * so the leaf blocks WASD. Closing it on the camera stalls the leaf until
 * you step aside. A named destination loads that interior. An empty
 * destination loads the outdoor grid around that door’s arrival point.
 */
public final class DoorSwing {
    /** GMST {@code iMaxActivateDist}. */
    public static final float MAX_ACTIVATE = 192f;

    // OpenMW apps/openmw/mwworld/worldimp.cpp:883-891 @ f4bec41:
    // getMaxActivationDistance() returns the GMST iMaxActivateDist int;
    // Java keeps MAX_ACTIVATE (192f) as the fallback when the GMST is
    // absent. A numeric GMST value above zero wins; anything else
    // (null, a string, zero or negative) falls back to MAX_ACTIVATE.
    public static float maxActivateDistance(Object gmstValue) {
        if (gmstValue instanceof Number number) {
            float value = number.floatValue();
            if (value > 0f) {
                return value;
            }
        }
        return MAX_ACTIVATE;
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:883-891 @ f4bec41:
    // a config override >= 0 wins over the GMST (0 is legal);
    // below zero (or NaN, which fails >= 0) delegates to the GMST.
    public static float maxActivateDistance(float override, Object gmstValue) {
        if (override >= 0f) {
            return override;
        }
        return maxActivateDistance(gmstValue);
    }

    // OpenMW apps/openmw/mwworld/worldimp.cpp:916 + :3428-3433,
    // components/misc/constants.hpp:11 @ f4bec41: telekinesis extends
    // the pick range by feetToGameUnits(magnitude), i.e. magnitude
    // times ceil(UnitsPerFoot) = magnitude * 22.
    public static float telekinesisMaxDistance(float baseDistance, float telekinesisMagnitude) {
        return baseDistance + telekinesisMagnitude * 22f;
    }

    // OpenMW mwclass/door.cpp:247-253 @ f4bec41: a door allows telekinesis
    // unless it is an unlocked, untrapped teleport door.
    public static boolean allowTelekinesisDoor(boolean teleport, boolean locked, String trap) {
        return !(teleport && !locked && (trap == null || trap.isEmpty()));
    }

    // OpenMW mwclass/actor.cpp:60-63 @ f4bec41: Actor::allowTelekinesis
    // returns false unconditionally (actor.hpp:19,55 declaration; NPCs
    // and creatures register through Actor, corpses included).
    public static boolean allowTelekinesisActor() {
        return false;
    }

    static final float RAD_PER_SEC = (float) Math.toRadians(90);

    public enum State {
        Idle,
        Opening,
        Closing
    }

    public static final class Placed {
        public final SceneNode node;
        public final String refId;
        /** Retained placement identity for scripted activation (interpretercontext.cpp:440-459 @ f4bec41). */
        public CellRef cellRef;
        public final boolean teleport;
        public final String destCell;
        public final float[] destPos = new float[3];
        public final float[] destRot = new float[3];
        public final float[] pos = new float[3];
        public final float[] closedRot = new float[3];
        public final float[] liveRot = new float[3];
        public final float scale;
        public State state = State.Idle;
        float rotBefore;
        boolean turned;
        boolean reached;

        Placed(SceneNode node, CellRef ref) {
            this.node = node;
            this.refId = ref.refId;
            this.teleport = ref.teleport;
            this.destCell = ref.destCell;
            this.scale = ref.scale;
            System.arraycopy(ref.pos, 0, pos, 0, 3);
            System.arraycopy(ref.rot, 0, closedRot, 0, 3);
            System.arraycopy(ref.rot, 0, liveRot, 0, 3);
            System.arraycopy(ref.destPos, 0, destPos, 0, 3);
            System.arraycopy(ref.destRot, 0, destRot, 0, 3);
        }

        float minRot() {
            return closedRot[2];
        }

        float maxRot() {
            return closedRot[2] + RAD_PER_SEC;
        }
    }

    public static final class InteriorTeleport {
        public final String destCell;
        public final float[] destPos;
        public final float[] destRot;

        InteriorTeleport(String destCell, float[] destPos, float[] destRot) {
            this.destCell = destCell;
            this.destPos = destPos;
            this.destRot = destRot;
        }

        /** Builds a teleport destination (Recall/mark jumps). */
        public static InteriorTeleport to(String destCell, float[] destPos, float[] destRot) {
            return new InteriorTeleport(destCell, destPos, destRot);
        }
    }

    public static final class Hit {
        public final Placed door;
        public final float dist;

        Hit(Placed door, float dist) {
            this.door = door;
            this.dist = dist;
        }
    }

    public final List<Placed> doors = new ArrayList<>();
    private InteriorTeleport pendingTeleport;
    private final Ray ray = new Ray();
    private final BoundingBox box = new BoundingBox();
    private final Vector3 hit = new Vector3();

    public void clear() {
        doors.clear();
        pendingTeleport = null;
    }

    public InteriorTeleport consumeInteriorTeleport() {
        InteriorTeleport t = pendingTeleport;
        pendingTeleport = null;
        return t;
    }

    public Placed add(SceneNode node, CellRef ref) {
        Placed placed = new Placed(node, ref);
        placed.cellRef = ref;
        doors.add(placed);
        return placed;
    }

    public int swingCount() {
        int n = 0;
        for (Placed d : doors) {
            if (!d.teleport) {
                n++;
            }
        }
        return n;
    }

    public int teleportCount() {
        return doors.size() - swingCount();
    }

    public void process(float duration) {
        for (Placed door : doors) {
            door.turned = false;
            if (door.state != State.Idle) {
                rotateDoor(door, duration);
            }
        }
    }

    /**
     * If this frame’s swing overlaps the camera, put the leaf back. The door
     * stays opening or closing and tries again once you step aside.
     */
    public boolean blockOnPlayer(Vector3 eye) {
        boolean rewound = false;
        for (Placed door : doors) {
            if (!door.turned) {
                continue;
            }
            door.turned = false;
            if (eye != null && BulletWorld.hitsPlayer(door.node, eye.x, eye.y, eye.z)) {
                door.liveRot[2] = door.rotBefore;
                door.reached = false;
                EsmTransforms.setLocal(door.node.local, door.pos, door.liveRot, door.scale);
                door.node.moved = true;
                rewound = true;
            } else if (door.reached) {
                door.state = State.Idle;
            }
        }
        return rewound;
    }

    public Hit nearest(Vector3 origin, Vector3 direction, float maxDist) {
        ray.set(origin, direction);
        Hit best = null;
        for (Placed door : doors) {
            box.inf();
            door.node.collectAabb(box);
            if (!box.isValid() || !Intersector.intersectRayBounds(ray, box, hit)) {
                continue;
            }
            float dist = origin.dst(hit);
            if (dist <= maxDist && (best == null || dist < best.dist)) {
                best = new Hit(door, dist);
            }
        }
        return best;
    }

    public String activate(Hit picked) {
        pendingTeleport = null;
        Placed door = picked.door;
        if (door.teleport) {
            if (door.destCell.isEmpty()) {
                pendingTeleport = new InteriorTeleport("", door.destPos, door.destRot);
                int gx = LandRecord.cellGrid(door.destPos[0]);
                int gy = LandRecord.cellGrid(door.destPos[1]);
                return "door teleport exterior " + door.refId + " -> (" + gx + "," + gy + ")";
            }
            pendingTeleport = new InteriorTeleport(door.destCell, door.destPos, door.destRot);
            return "door teleport " + door.refId + " -> " + door.destCell;
        }
        activateDoor(door);
        return "door " + door.refId + " " + door.state;
    }

    void activateDoor(Placed door) {
        switch (door.state) {
            case Idle -> door.state = door.liveRot[2] == door.closedRot[2] ? State.Opening : State.Closing;
            case Closing -> door.state = State.Opening;
            default -> door.state = State.Closing;
        }
    }

    boolean rotateDoor(Placed door, float duration) {
        float minRot = door.minRot();
        float maxRot = door.maxRot();
        door.rotBefore = door.liveRot[2];
        float diff = duration * RAD_PER_SEC * (door.state == State.Opening ? 1f : -1f);
        float targetRot = clamp(door.liveRot[2] + diff, minRot, maxRot);
        door.liveRot[2] = targetRot;
        door.turned = targetRot != door.rotBefore;
        EsmTransforms.setLocal(door.node.local, door.pos, door.liveRot, door.scale);
        door.node.moved = true;
        door.reached = (targetRot == maxRot && door.state != State.Idle) || targetRot == minRot;
        return door.reached;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
