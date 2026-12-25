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
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemUnit;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * E on a world item: the mesh leaves the scene and its Bullet hull goes
 * with it. A winning book pick never reaches this take path from the E
 * key (JvmMwApp opens the reading pane first); {@code activate} on a
 * book only logs its line, which is what the scripted Activate default
 * still produces. Fixture lights that you cannot carry stay put.
 */
public final class ItemTake {
    public static final class Hit {
        public final Placed item;
        public final float dist;

        Hit(Placed item, float dist) {
            this.item = item;
            this.dist = dist;
        }
    }

    public static final class Placed {
        public final SceneNode node;
        public final String refId;
        public final String rec;
        public final boolean book;
        public final String takeKey;
        /** Retained placement identity for scripted activation (interpretercontext.cpp:440-459 @ f4bec41). */
        public CellRef cellRef;
        /** The placed item as one unit (charge, soul, owner), from its CellRef. */
        public final ItemUnit unit;
        CellLight light;

        Placed(SceneNode node, String refId, String rec, boolean book, String takeKey, ItemUnit unit) {
            this.node = node;
            this.refId = refId;
            this.rec = rec;
            this.book = book;
            this.takeKey = takeKey;
            this.unit = unit;
        }
    }

    public final List<Placed> items = new ArrayList<>();
    private final Ray ray = new Ray();
    private final BoundingBox box = new BoundingBox();
    private final Vector3 hit = new Vector3();

    public void clear() {
        items.clear();
    }

    public Placed add(SceneNode node, CellRef ref, EsmObject obj) {
        // NAM9 count rides the unit; an absent subrecord leaves CellRef's default 1.
        ItemUnit unit = new ItemUnit(ref.refId, obj, ref.count);
        unit.chargeInt = ref.chargeInt;
        unit.chargeFloat = ref.chargeFloat;
        unit.chargeIntRemainder = ref.chargeIntRemainder;
        unit.enchantmentCharge = ref.enchantmentCharge;
        unit.soul = ref.soul;
        unit.owner = ref.owner;
        unit.faction = ref.faction;
        unit.factionRank = ref.factionRank;
        unit.globalVariable = ref.globalVariable;
        Placed placed = new Placed(node, ref.refId, obj.rec, "BOOK".equals(obj.rec), ref.takeKey(), unit);
        placed.cellRef = ref;
        items.add(placed);
        return placed;
    }

    public void bindLight(SceneNode node, CellLight light) {
        for (Placed item : items) {
            if (item.node == node) {
                item.light = light;
                return;
            }
        }
    }

    public int takeCount() {
        int n = 0;
        for (Placed item : items) {
            if (!item.book) {
                n++;
            }
        }
        return n;
    }

    public Hit nearest(Vector3 origin, Vector3 direction, float maxDist) {
        ray.set(origin, direction);
        Hit best = null;
        for (Placed item : items) {
            box.inf();
            item.node.collectAabb(box);
            if (!box.isValid() || !Intersector.intersectRayBounds(ray, box, hit)) {
                continue;
            }
            float dist = origin.dst(hit);
            if (dist <= maxDist && (best == null || dist < best.dist)) {
                best = new Hit(item, dist);
            }
        }
        return best;
    }

    public String activate(Hit picked, CellLighting lighting) {
        Placed item = picked.item;
        if (item.book) {
            return "book " + item.refId;
        }
        item.node.removeFromParent();
        BulletWorld.remove(item.node);
        if (item.light != null) {
            lighting.lights.remove(item.light);
        }
        Iterator<Placed> it = items.iterator();
        while (it.hasNext()) {
            if (it.next() == item) {
                it.remove();
                break;
            }
        }
        return "take " + item.refId;
    }
}
