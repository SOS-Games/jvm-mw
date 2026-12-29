package io.github.jvmmw.render;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Walk-swap ownership: kept-tile actors and chunks move to the new builder,
 * so every mesh under them must move dispose ownership too. Rigid meshes
 * (outside actor.skins) and merged chunk meshes left in the old lists were
 * disposed under the live scene (netch stretch/explosion) once the old
 * builder tore down.
 */
class WalkSwapOwnershipTest {

    @Test
    void takeActorsTransfersRigidAndSkinMeshOwnership() throws Exception {
        MeshGpu rigid = bareMesh();
        MeshGpu skin = bareMesh();
        MeshGpu unowned = bareMesh();
        SceneNode tile = tileAt(5, -11);
        SceneNode placed = new SceneNode();
        tile.addChild(placed);
        SceneNode jelly = new SceneNode();
        jelly.meshes.add(new MeshInstance(rigid));
        placed.addChild(jelly);
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(placed, null, Map.of());
        MeshInstance skinInst = new MeshInstance(skin);
        placed.meshes.add(skinInst);
        actor.skins.add(skinInst);

        NpcMannequin live = new NpcMannequin(null);
        live.actors().add(actor);
        ownedGpus(live).addAll(List.of(rigid, skin, unowned));

        NpcMannequin next = new NpcMannequin(null);
        next.takeActorsFrom(live, Set.of(CellSceneBuilder.gridKeyOf(5, -11)));

        assertTrue(next.actors().contains(actor));
        assertFalse(live.actors().contains(actor));
        assertTrue(ownedGpus(next).contains(rigid), "rigid mesh ownership must transfer");
        assertTrue(ownedGpus(next).contains(skin), "skin mesh ownership must transfer");
        assertFalse(ownedGpus(live).contains(rigid));
        assertFalse(ownedGpus(next).contains(unowned), "unrelated meshes stay behind");
        assertTrue(ownedGpus(live).contains(unowned));
    }

    @Test
    void takeActorsLeavesLeavingTileActorsBehind() throws Exception {
        MeshGpu rigid = bareMesh();
        SceneNode tile = tileAt(9, 9);
        SceneNode placed = new SceneNode();
        tile.addChild(placed);
        placed.meshes.add(new MeshInstance(rigid));
        NpcMannequin.NpcActor actor = new NpcMannequin.NpcActor(placed, null, Map.of());

        NpcMannequin live = new NpcMannequin(null);
        live.actors().add(actor);
        ownedGpus(live).add(rigid);

        NpcMannequin next = new NpcMannequin(null);
        next.takeActorsFrom(live, Set.of(CellSceneBuilder.gridKeyOf(5, -11)));

        assertTrue(live.actors().contains(actor));
        assertFalse(next.actors().contains(actor));
        assertTrue(ownedGpus(live).contains(rigid));
    }

    @Test
    void transferMeshOwnershipMovesOnlyOwnedMembership() throws Exception {
        MeshGpu moved = bareMesh();
        MeshGpu stays = bareMesh();
        MeshGpu alreadyMine = bareMesh();
        List<MeshGpu> from = new ArrayList<>(List.of(moved, stays));
        List<MeshGpu> to = new ArrayList<>(List.of(alreadyMine));
        Set<MeshGpu> owned = Collections.newSetFromMap(new IdentityHashMap<>());
        owned.add(moved);

        CellSceneBuilder.transferMeshOwnership(from, to, owned);

        assertEquals(List.of(stays), from);
        assertEquals(List.of(alreadyMine, moved), to);
    }

    @Test
    void collectSubtreeMeshesFindsNestedRigidMeshes() throws Exception {
        MeshGpu top = bareMesh();
        MeshGpu deep = bareMesh();
        SceneNode root = new SceneNode();
        root.meshes.add(new MeshInstance(top));
        SceneNode mid = new SceneNode();
        SceneNode leaf = new SceneNode();
        leaf.meshes.add(new MeshInstance(deep));
        mid.addChild(leaf);
        root.addChild(mid);

        Set<MeshGpu> out = Collections.newSetFromMap(new IdentityHashMap<>());
        NpcMannequin.collectSubtreeMeshes(root, out);

        assertEquals(Set.of(top, deep), out);
    }

    private static SceneNode tileAt(int gx, int gy) {
        SceneNode tile = new SceneNode();
        tile.tile = true;
        tile.tileGx = gx;
        tile.tileGy = gy;
        return tile;
    }

    @SuppressWarnings("unchecked")
    private static List<MeshGpu> ownedGpus(NpcMannequin mannequin) throws Exception {
        Field field = NpcMannequin.class.getDeclaredField("ownedGpus");
        field.setAccessible(true);
        return (List<MeshGpu>) field.get(mannequin);
    }

    private static MeshGpu bareMesh() throws Exception {
        Field theUnsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        sun.misc.Unsafe unsafe = (sun.misc.Unsafe) theUnsafe.get(null);
        return (MeshGpu) unsafe.allocateInstance(MeshGpu.class);
    }
}
