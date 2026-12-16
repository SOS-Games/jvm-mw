package io.github.jvmmw.render;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.Locale;
import java.util.Random;

/**
 * Arrows and bolts in flight, owned by the cell builder and stepped
 * beside the mannequin update. Sixty-four preallocated slots carry GL
 * flight state (y up), the frozen attacker snapshot, and one lazily
 * built visual each; spawning and stepping allocate nothing. Each step
 * sweeps the whole travelled segment: Bullet answers for world
 * geometry, placed-node boxes answer for actors, and the nearer wins
 * with actors taking ties. Impacts resolve through the mannequin at
 * arrival, never at release. A slot with no free place refuses the
 * shot; age and path caps park any leak.
 */
public final class ProjectilePool {
    private static final int CAPACITY = 64;
    private static final float MAX_AGE_SECONDS = 5.0f;
    private static final float MAX_PATH_LENGTH = 6000f;
    private static final float VISUAL_RADIUS = 96f;

    private static final class Slot {
        boolean active;
        float px;
        float py;
        float pz;
        float vx;
        float vy;
        float vz;
        float age;
        float pathLength;
        float rawDamage;
        int skill;
        int agility;
        int luck;
        int strength;
        float fatigueTerm;
        float weaponWeight;
        float draw;
        /** Shooter placed node, or null for a player shot. */
        SceneNode shooterPlaced;
        /** Firing weapon for an arrow (enchant on hit); null for bolts. */
        EsmObject weapon;
        /** True for a spell bolt: gravity-free flight carrying effect lines. */
        boolean bolt;
        EsmSpell spell;
        EsmMagicEffect[] mgefs;
        /** Caster snapshot frozen at cast time, for the resistance roll on impact. */
        float casterWillpower;
        float casterLuck;
        float casterFatigueTerm;
        float casterUncappedChance;
        SceneNode node;
        String builtAmmoKey = "";
    }

    private final Slot[] slots = new Slot[CAPACITY];
    private SceneNode holder;
    private int activeCount;
    private final BoundingBox box = new BoundingBox();
    private final Vector3 fwd = new Vector3();
    private final Vector3 xAxis = new Vector3();
    private final Vector3 yAxis = new Vector3();
    private final Vector3 zAxis = new Vector3();
    private final Vector3 posVec = new Vector3();
    private final Matrix4 mat = new Matrix4();
    private final CombatRules.Fighter attacker = new CombatRules.Fighter();
    private final MagicRules.Caster boltCaster = new MagicRules.Caster();

    public ProjectilePool() {
        for (int i = 0; i < CAPACITY; i++) {
            slots[i] = new Slot();
        }
    }

    /**
     * Hang the visual holder under the cell root with the inverse root
     * pose, so slot locals are plain GL poses. Re-attach moves the holder
     * to a new cell root.
     */
    public void attach(SceneNode cellRoot) {
        if (cellRoot == null) {
            return;
        }
        if (holder == null) {
            holder = new SceneNode();
            holder.name = "projectiles";
            holder.actor = true;
        }
        if (holder.parent != cellRoot) {
            if (holder.parent != null) {
                holder.removeFromParent();
            }
            cellRoot.addChild(holder);
            holder.local.set(cellRoot.local).inv();
            holder.moved = true;
        }
    }

    /** Park every slot and take the visuals off the old cell root. */
    public void clear() {
        for (Slot slot : slots) {
            slot.active = false;
            slot.bolt = false;
            slot.spell = null;
            slot.mgefs = null;
            slot.weapon = null;
            if (slot.node != null) {
                slot.node.visible = false;
            }
        }
        activeCount = 0;
        if (holder != null) {
            holder.removeFromParent();
        }
    }

    /** Shots currently in flight (F3 readout). */
    public int activeShots() {
        return activeCount;
    }

    /**
     * Launch one shot from a GL point along a GL velocity, freezing the
     * attacker snapshot for the impact roll. False when no slot is free.
     */
    public boolean spawn(float px, float py, float pz, float vx, float vy, float vz,
                         double rawDamage, int skill, int agility, int luck, int strength,
                         float fatigueTerm, float weaponWeight, float draw,
                         SceneNode shooterPlaced, EsmObject ammo, EsmObject weapon) {
        if (holder == null) {
            return false;
        }
        Slot slot = null;
        for (Slot candidate : slots) {
            if (!candidate.active) {
                slot = candidate;
                break;
            }
        }
        if (slot == null) {
            return false;
        }
        slot.active = true;
        slot.px = px;
        slot.py = py;
        slot.pz = pz;
        slot.vx = vx;
        slot.vy = vy;
        slot.vz = vz;
        slot.age = 0f;
        slot.pathLength = 0f;
        slot.rawDamage = (float) rawDamage;
        slot.skill = skill;
        slot.agility = agility;
        slot.luck = luck;
        slot.strength = strength;
        slot.fatigueTerm = fatigueTerm;
        slot.weaponWeight = weaponWeight;
        slot.draw = draw;
        slot.shooterPlaced = shooterPlaced;
        slot.weapon = weapon;
        slot.bolt = false;
        slot.spell = null;
        slot.mgefs = null;
        slot.casterWillpower = 0f;
        slot.casterLuck = 0f;
        slot.casterFatigueTerm = 1f;
        slot.casterUncappedChance = 100f;
        ensureNode(slot);
        ensureVisual(slot, ammo);
        orient(slot);
        slot.node.visible = !slot.node.children.isEmpty();
        activeCount++;
        return true;
    }

    /**
     * Launch one spell bolt: gravity-free flight carrying the spell's
     * effect lines and the caster snapshot frozen at cast time. No
     * model resolves for a bolt, so it flies invisible like an arrow
     * with a missing model. False when no slot is free.
     */
    public boolean spawnBolt(float px, float py, float pz, float vx, float vy, float vz,
                             EsmSpell spell, EsmMagicEffect[] mgefs,
                             float casterWillpower, float casterLuck, float casterFatigueTerm,
                             float casterUncappedChance, SceneNode shooterPlaced) {
        if (holder == null) {
            return false;
        }
        Slot slot = null;
        for (Slot candidate : slots) {
            if (!candidate.active) {
                slot = candidate;
                break;
            }
        }
        if (slot == null) {
            return false;
        }
        slot.active = true;
        slot.px = px;
        slot.py = py;
        slot.pz = pz;
        slot.vx = vx;
        slot.vy = vy;
        slot.vz = vz;
        slot.age = 0f;
        slot.pathLength = 0f;
        slot.rawDamage = 0f;
        slot.skill = 0;
        slot.agility = 0;
        slot.luck = 0;
        slot.strength = 0;
        slot.fatigueTerm = 1f;
        slot.weaponWeight = 0f;
        slot.draw = 0f;
        slot.shooterPlaced = shooterPlaced;
        slot.weapon = null;
        slot.bolt = true;
        slot.spell = spell;
        slot.mgefs = mgefs;
        slot.casterWillpower = casterWillpower;
        slot.casterLuck = casterLuck;
        slot.casterFatigueTerm = casterFatigueTerm;
        slot.casterUncappedChance = casterUncappedChance;
        ensureNode(slot);
        ensureVisual(slot, null);
        orient(slot);
        slot.node.visible = !slot.node.children.isEmpty();
        activeCount++;
        return true;
    }

    /** Advance every shot one frame: gravity, swept tests, impact dispatch. */
    public void step(float dt, NpcMannequin mannequin, Random rng) {
        if (dt <= 0f || mannequin == null || rng == null) {
            return;
        }
        float gravity = (float) CombatRules.PROJECTILE_GRAVITY;
        for (Slot slot : slots) {
            if (!slot.active) {
                continue;
            }
            slot.age += dt;
            if (!slot.bolt) {
                slot.vy -= gravity * dt;
            }
            float x0 = slot.px;
            float y0 = slot.py;
            float z0 = slot.pz;
            float x1 = x0 + slot.vx * dt;
            float y1 = y0 + slot.vy * dt;
            float z1 = z0 + slot.vz * dt;
            float segDx = x1 - x0;
            float segDy = y1 - y0;
            float segDz = z1 - z0;
            float segLen = (float) Math.sqrt(segDx * segDx + segDy * segDy + segDz * segDz);
            float fWorld = BulletWorld.projectileSweep(x0, y0, z0, x1, y1, z1);
            float fActor = -1f;
            SceneNode hitPlaced = null;
            boolean hitPlayer = false;
            boolean skipShooter = ProjectileMath.ownerSkipped(slot.pathLength);
            int count = mannequin.actorCount();
            for (int i = 0; i < count; i++) {
                if (!mannequin.actorLivingAt(i)) {
                    continue;
                }
                SceneNode placed = mannequin.actorPlacedAt(i);
                if (skipShooter && placed == slot.shooterPlaced) {
                    continue;
                }
                box.inf();
                placed.collectAabb(box);
                if (!box.isValid()) {
                    continue;
                }
                float f = ProjectileMath.segmentAabbFraction(x0, y0, z0, x1, y1, z1,
                    box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z);
                if (f >= 0f && (fActor < 0f || f < fActor)) {
                    fActor = f;
                    hitPlaced = placed;
                    hitPlayer = false;
                }
            }
            if (slot.shooterPlaced != null && mannequin.fillPlayerBox(box)) {
                float f = ProjectileMath.segmentAabbFraction(x0, y0, z0, x1, y1, z1,
                    box.min.x, box.min.y, box.min.z, box.max.x, box.max.y, box.max.z);
                if (f >= 0f && (fActor < 0f || f < fActor)) {
                    fActor = f;
                    hitPlaced = null;
                    hitPlayer = true;
                }
            }
            boolean hasWorld = fWorld >= 0f && fWorld <= 1f;
            boolean hasActor = fActor >= 0f && fActor <= 1f;
            if (hasActor && (!hasWorld || fActor <= fWorld)) {
                slot.px = x0 + segDx * fActor;
                slot.py = y0 + segDy * fActor;
                slot.pz = z0 + segDz * fActor;
                slot.pathLength += segLen * fActor;
                resolveActorHit(slot, mannequin, rng, hitPlaced, hitPlayer);
                despawn(slot);
            } else if (hasWorld) {
                slot.px = x0 + segDx * fWorld;
                slot.py = y0 + segDy * fWorld;
                slot.pz = z0 + segDz * fWorld;
                slot.pathLength += segLen * fWorld;
                despawn(slot);
            } else {
                slot.px = x1;
                slot.py = y1;
                slot.pz = z1;
                slot.pathLength += segLen;
                if (slot.age > MAX_AGE_SECONDS || slot.pathLength > MAX_PATH_LENGTH) {
                    despawn(slot);
                } else {
                    orient(slot);
                }
            }
        }
    }

    private void resolveActorHit(Slot slot, NpcMannequin mannequin, Random rng,
                                 SceneNode hitPlaced, boolean hitPlayer) {
        if (slot.bolt) {
            // No hit roll, armor, or block: the cast roll already
            // happened; resistance rolled at application is the armor.
            boltCaster.willpower = slot.casterWillpower;
            boltCaster.luck = slot.casterLuck;
            boltCaster.fatigueTerm = slot.casterFatigueTerm;
            boltCaster.uncappedChance = slot.casterUncappedChance;
            if (hitPlayer) {
                mannequin.spellHitPlayer(slot.spell, slot.mgefs, boltCaster);
            } else if (hitPlaced != null) {
                mannequin.spellStrike(hitPlaced, slot.spell, slot.mgefs, boltCaster,
                    slot.shooterPlaced == null);
            }
            return;
        }
        attacker.skill = slot.skill;
        attacker.agility = slot.agility;
        attacker.luck = slot.luck;
        attacker.strength = slot.strength;
        attacker.blockSkill = 0;
        attacker.fatigueTerm = slot.fatigueTerm;
        attacker.armorRating = 0;
        attacker.hasShield = false;
        attacker.weaponWeight = slot.weaponWeight;
        attacker.attackStrength = slot.draw;
        if (hitPlayer) {
            mannequin.rangedHitPlayer(attacker, slot.rawDamage, rng);
        } else if (hitPlaced != null) {
            CombatRules.Strike strike = mannequin.rangedStrike(hitPlaced, attacker, slot.rawDamage, rng,
                slot.shooterPlaced == null);
            if (strike != null && strike.hit && slot.shooterPlaced == null && slot.weapon != null) {
                mannequin.applyWeaponEnchantByPlayer(hitPlaced, slot.weapon);
            }
        }
    }

    private void despawn(Slot slot) {
        slot.active = false;
        activeCount--;
        if (slot.node != null) {
            slot.node.visible = false;
            // Park the cull box far below so the shadow pass skips the hidden visual too.
            slot.node.boundAround(0f, -100000f, 0f, 1f);
            slot.node.moved = true;
        }
    }

    private void ensureNode(Slot slot) {
        if (slot.node == null) {
            slot.node = new SceneNode();
            slot.node.name = "shot";
            holder.addChild(slot.node);
        }
    }

    /** Point the slot visual along its velocity at its position (GL space). */
    private void orient(Slot slot) {
        fwd.set(slot.vx, slot.vy, slot.vz);
        if (fwd.len2() < 1e-12f) {
            fwd.set(0f, 0f, -1f);
        } else {
            fwd.nor();
        }
        zAxis.set(-fwd.x, -fwd.y, -fwd.z);
        xAxis.set(0f, 1f, 0f).crs(zAxis);
        if (xAxis.len2() < 1e-12f) {
            xAxis.set(1f, 0f, 0f).crs(zAxis);
        }
        xAxis.nor();
        yAxis.set(zAxis).crs(xAxis);
        posVec.set(slot.px, slot.py, slot.pz);
        mat.set(xAxis, yAxis, zAxis, posVec);
        slot.node.local.set(mat);
        slot.node.moved = true;
        slot.node.boundAround(slot.px, slot.py, slot.pz, VISUAL_RADIUS);
    }

    /** Swap the slot visual to this ammo kind's model. A missing model stays invisible. */
    private void ensureVisual(Slot slot, EsmObject ammo) {
        String key = "";
        String model = "";
        if (ammo != null) {
            model = ammo.model == null ? "" : ammo.model;
            key = ammo.id == null || ammo.id.isEmpty()
                ? model.toLowerCase(Locale.ROOT) : ammo.id.toLowerCase(Locale.ROOT);
        }
        if (key.equals(slot.builtAmmoKey)) {
            return;
        }
        slot.builtAmmoKey = key;
        for (int i = slot.node.children.size() - 1; i >= 0; i--) {
            slot.node.children.get(i).removeFromParent();
        }
        if (model.isEmpty()) {
            return;
        }
        try {
            String vfs = TexturePaths.normalizeMeshPath(model);
            slot.node.addChild(NpcMannequin.cloneTree(GpuCache.meshTemplate(vfs)));
        } catch (Exception e) {
            Gdx.app.log("ProjectilePool", "shot visual missing model=" + model);
        }
    }
}
