package io.github.jvmmw.render;

import java.util.List;

/**
 * Feeds live actor paths into {@link ActorsPathsDebug} (the ActorsPaths
 * debug overlay): each walking, living actor publishes its dest-then-
 * waypoints flattening with its TES position as start and the last
 * waypoint (else the dest) as end; every other actor is removed.
 *
 * <p>Java-only feeder: upstream pushes (path, agentBounds, start, end)
 * from AiPackage through World::updateActorPath
 * (aipackage.cpp:118,206 @ f4bec41); here the same values derive from
 * retained NpcActor state. NpcActor has no destZ field, so the dest
 * corner falls back to tesPos[2] (disclosed divergence). The climb is
 * TES-space (ActorsPathsDebug is TES space), unlike the Recast-unit
 * NavmeshBaker.walkableClimb().
 */
public final class ActorsPathsPublisher {

    // OpenMW components/misc/constants.hpp:43 @ f4bec41 (sStepSizeUp; settings.cpp:56 mMaxClimb, agentpath.cpp:52)
    public static final float TES_MAX_CLIMB = 34f;

    // OpenMW apps/openmw/mwrender/actorspaths.cpp:68-88 @ f4bec41
    public void publish(ActorsPathsDebug sink, List<NpcMannequin.NpcActor> actors, Object cell) {
        if (sink == null || actors == null) {
            return;
        }
        for (NpcMannequin.NpcActor actor : actors) {
            if (actor == null) {
                continue;
            }
            if (actor.walking && !actor.dead) {
                float startX = actor.tesPos[0];
                float startY = actor.tesPos[1];
                float startZ = actor.tesPos[2];
                float[] path = new float[3 + actor.waypoints.size() * 3];
                path[0] = actor.destX;
                path[1] = actor.destY;
                path[2] = startZ;
                for (int i = 0; i < actor.waypoints.size(); i++) {
                    float[] waypoint = actor.waypoints.get(i);
                    path[3 + i * 3] = waypoint[0];
                    path[3 + i * 3 + 1] = waypoint[1];
                    path[3 + i * 3 + 2] = waypoint[2];
                }
                float endX;
                float endY;
                float endZ;
                if (!actor.waypoints.isEmpty()) {
                    float[] last = actor.waypoints.get(actor.waypoints.size() - 1);
                    endX = last[0];
                    endY = last[1];
                    endZ = last[2];
                } else {
                    endX = actor.destX;
                    endY = actor.destY;
                    endZ = startZ;
                }
                sink.update(actor, cell, path, startX, startY, startZ, endX, endY, endZ,
                    ActorsPathsDebug.ShapeType.CYLINDER, actor.halfX, actor.halfY, actor.halfZ, TES_MAX_CLIMB);
            } else {
                // OpenMW apps/openmw/mwrender/actorspaths.cpp:90-98 @ f4bec41
                sink.remove(actor);
            }
        }
    }
}
