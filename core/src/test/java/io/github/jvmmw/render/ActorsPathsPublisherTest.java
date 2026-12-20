package io.github.jvmmw.render;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * ActorsPathsPublisher over synthetic actors (actorspaths.cpp:68-98 @ f4bec41).
 * ActorsPathsDebug is final, so these tests drive the real sink and read
 * back its stored bundles instead of subclassing it to record calls.
 */
class ActorsPathsPublisherTest {
    private static final float EPS = 1e-5f;

    private static NpcMannequin.NpcActor actor(float x, float y, float z) {
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(
            new SceneNode(), new SceneNode(), Map.of());
        actor.tesPos[0] = x;
        actor.tesPos[1] = y;
        actor.tesPos[2] = z;
        return actor;
    }

    private static void assertVert(float[] xyz, int vertex, float x, float y, float z) {
        assertEquals(x, xyz[vertex * 3], EPS, "x of vert " + vertex);
        assertEquals(y, xyz[vertex * 3 + 1], EPS, "y of vert " + vertex);
        assertEquals(z, xyz[vertex * 3 + 2], EPS, "z of vert " + vertex);
    }

    @Test
    void walkingActorPublishesDestThenWaypoints() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        Object cell = new Object();
        NpcMannequin.NpcActor actor = actor(100, 200, 50);
        actor.walking = true;
        actor.destX = 150;
        actor.destY = 260;
        actor.halfX = 10;
        actor.halfY = 20;
        actor.halfZ = 30;
        actor.waypoints.add(new float[] {180, 300, 60});
        actor.waypoints.add(new float[] {220, 340, 70});

        new ActorsPathsPublisher().publish(sink, List.of(actor), cell);

        assertEquals(1, sink.size());
        ActorsPathsDebug.AgentPath path = sink.get(actor);
        assertNotNull(path);
        // Cylinder radius = max(10, 20) = 20; height = 2 * 30 = 60; climb = 34.
        assertEquals(20f, path.radius, 0f);
        assertEquals(60f, path.height, 0f);
        assertEquals(34f, path.climb, 0f);
        // Strip: start, dest, 2 waypoints, end = 5 verts, each z + climb 34:
        // (100,200,50+34) (150,260,50+34) (180,300,60+34) (220,340,70+34) (220,340,70+34)
        // The dest corner z is the tesPos[2] = 50 fallback (no destZ field).
        assertEquals(15, path.strip.length);
        assertVert(path.strip, 0, 100, 200, 84);
        assertVert(path.strip, 1, 150, 260, 84);
        assertVert(path.strip, 2, 180, 300, 94);
        assertVert(path.strip, 3, 220, 340, 104);
        assertVert(path.strip, 4, 220, 340, 104);
    }

    @Test
    void walkingActorWithoutWaypointsEndsAtDest() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        NpcMannequin.NpcActor actor = actor(0, 0, 10);
        actor.walking = true;
        actor.destX = 30;
        actor.destY = 40;

        new ActorsPathsPublisher().publish(sink, List.of(actor), new Object());

        ActorsPathsDebug.AgentPath path = sink.get(actor);
        assertNotNull(path);
        // Defaults halfX = halfY = 30, halfZ = 64: radius = max(30, 30) = 30, height = 2 * 64 = 128.
        assertEquals(30f, path.radius, 0f);
        assertEquals(128f, path.height, 0f);
        // Strip: start, dest, end = 3 verts at z = 10 + 34 = 44 (dest z falls back to tesPos[2] = 10).
        assertEquals(9, path.strip.length);
        assertVert(path.strip, 0, 0, 0, 44);
        assertVert(path.strip, 1, 30, 40, 44);
        assertVert(path.strip, 2, 30, 40, 44);
        assertEquals(34f, ActorsPathsPublisher.TES_MAX_CLIMB, 0f);
    }

    @Test
    void idleActorIsRemoved() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        NpcMannequin.NpcActor actor = actor(0, 0, 0);
        actor.walking = true;
        actor.destX = 10;
        actor.destY = 10;
        ActorsPathsPublisher publisher = new ActorsPathsPublisher();
        publisher.publish(sink, List.of(actor), new Object());
        assertEquals(1, sink.size());

        actor.walking = false;
        publisher.publish(sink, List.of(actor), new Object());
        assertEquals(0, sink.size());
        assertNull(sink.get(actor));
    }

    @Test
    void deadActorIsRemovedEvenWhileWalking() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        NpcMannequin.NpcActor actor = actor(0, 0, 0);
        actor.walking = true;
        actor.dead = true;
        actor.destX = 10;
        actor.destY = 10;

        new ActorsPathsPublisher().publish(sink, List.of(actor), new Object());

        assertEquals(0, sink.size());
        assertNull(sink.get(actor));
    }

    @Test
    void nullSinkAndNullActorsAreNoOps() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        NpcMannequin.NpcActor actor = actor(0, 0, 0);
        actor.walking = true;
        ActorsPathsPublisher publisher = new ActorsPathsPublisher();

        publisher.publish(null, List.of(actor), new Object());
        publisher.publish(sink, null, new Object());
        assertEquals(0, sink.size());
    }

    @Test
    void nullActorEntriesAreSkipped() {
        ActorsPathsDebug sink = new ActorsPathsDebug(true);
        NpcMannequin.NpcActor actor = actor(0, 0, 0);
        actor.walking = true;
        actor.destX = 10;
        actor.destY = 10;

        new ActorsPathsPublisher().publish(sink, Arrays.asList(actor, null), new Object());

        assertEquals(1, sink.size());
        assertNotNull(sink.get(actor));
    }

    @Test
    void disabledSinkStoresNothing() {
        ActorsPathsDebug sink = new ActorsPathsDebug(false);
        NpcMannequin.NpcActor actor = actor(0, 0, 0);
        actor.walking = true;
        actor.destX = 10;
        actor.destY = 10;

        new ActorsPathsPublisher().publish(sink, List.of(actor), new Object());

        assertEquals(0, sink.size());
    }
}
