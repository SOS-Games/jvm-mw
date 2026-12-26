package io.github.jvmmw.render;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmMagicEffect;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmSpell;
import io.github.jvmmw.esm.MagicRules;
import io.github.jvmmw.resource.TexturePaths;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;

import java.util.Locale;
import java.util.Random;
import java.util.function.Function;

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
    private static final int FLASH_CAPACITY = 8;
    private static final float FLASH_SECONDS = 0.28f;
    /** Bolt/flash glow colors by element index: fire, frost, shock, poison, other. */
    private static final float[][] ELEMENT_COLORS = {
        {1.0f, 0.42f, 0.08f},
        {0.45f, 0.85f, 1.0f},
        {0.62f, 0.55f, 1.0f},
        {0.35f, 1.0f, 0.35f},
        {0.75f, 0.85f, 1.0f},
        {0.45f, 0.45f, 0.45f},
    };

    /** Element index of the grey failed-cast fizzle puff. */
    public static final int FIZZLE_KIND = 5;

    static final class Slot {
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
        float fortifyAttack;
        float blind;
        /** Shooter placed node, or null for a player shot. */
        SceneNode shooterPlaced;
        /** Firing weapon for an arrow (enchant on hit); null for bolts. */
        EsmObject weapon;
        /** Arrow or bolt item in flight, for the inventory store chance. */
        EsmObject ammo;
        /** True for a spell bolt: gravity-free flight carrying effect lines. */
        boolean bolt;
        /** True when the visual is a raw ammo mesh whose tip points along local +Y. */
        boolean visualYForward;
        EsmSpell spell;
        EsmMagicEffect[] mgefs;
        /** Caster snapshot frozen at cast time, for the resistance roll on impact. */
        float casterWillpower;
        float casterLuck;
        float casterFatigueTerm;
        float casterUncappedChance;
        SceneNode node;
        String builtAmmoKey = "";
        /** Element index of this flight's spell (bolts only). */
        int element;
        int builtBoltKind = -1;
    }

    private static final class FlashSlot {
        SceneNode node;
        MeshInstance[] instances;
        boolean active;
        float age;
        float life = FLASH_SECONDS;
        boolean fizzle;
        float px;
        float py;
        float pz;
    }

    private final Slot[] slots = new Slot[CAPACITY];
    private SceneNode holder;
    /** Spell-hit bursts owner (batch-next28); null until the cell builder wires it. */
    private ParticleBursts bursts;

    public void setBursts(ParticleBursts bursts) {
        this.bursts = bursts;
    }

    /**
     * Spell-bolt impact notification for hit-sound playback: fired
     * once per forwardBurst at the interpolated GL hit point with
     * the slot element and effect lines, mirroring burst forwarding
     * beside it. Upstream resolves and plays each line's hit sound
     * after inflict centers on the hit position
     * (projectilemanager.cpp:598,612 @ f4bec41;
     * spellcasting.cpp:559-569 @ f4bec41); resolution stays with
     * the integrator, the pool only forwards slot data. Fires
     * whether or not bursts are wired; null keeps today's
     * behaviour exactly.
     */
    @FunctionalInterface
    public interface ImpactSoundSink {
        void onImpact(float px, float py, float pz, int element, EsmMagicEffect[] mgefs);
    }

    /** Spell-bolt impact-sound owner; null until the cell builder wires it. */
    private ImpactSoundSink impactSoundSink;

    public void setImpactSoundSink(ImpactSoundSink sink) {
        this.impactSoundSink = sink;
    }

    /** Hit-NIF emitter definitions by magic effect (null: provisional bursts). */
    private Function<EsmMagicEffect, NifParticleRules.Definition> emitterResolver;

    public void setEmitterResolver(Function<EsmMagicEffect, NifParticleRules.Definition> resolver) {
        this.emitterResolver = resolver;
    }

    /** First firing effect's glow tint, or 0,0,0 (element table) when none. */
    private float[] slotTint(Slot slot) {
        if (slot.mgefs != null) {
            for (EsmMagicEffect mgef : slot.mgefs) {
                if (mgef != null && (mgef.red != 0f || mgef.green != 0f || mgef.blue != 0f)) {
                    return new float[] {mgef.red, mgef.green, mgef.blue};
                }
            }
        }
        return new float[] {0f, 0f, 0f};
    }

    void forwardBurst(Slot slot) {
        if (impactSoundSink != null) {
            impactSoundSink.onImpact(slot.px, slot.py, slot.pz, slot.element, slot.mgefs);
        }
        if (bursts == null) {
            return;
        }
        float[] tint = slotTint(slot);
        if (emitterResolver != null && slot.mgefs != null) {
            for (EsmMagicEffect mgef : slot.mgefs) {
                if (mgef == null) {
                    continue;
                }
                NifParticleRules.Definition def = emitterResolver.apply(mgef);
                if (def != null) {
                    bursts.spawnFromEmitter(def, slot.px, slot.py, slot.pz, null,
                        slot.element, tint[0], tint[1], tint[2], 0f);
                    return;
                }
            }
        }
        bursts.spawnBurst(slot.px, slot.py, slot.pz, slot.element,
            tint[0], tint[1], tint[2], 10f);
    }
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
    private final FlashSlot[] flashes = new FlashSlot[FLASH_CAPACITY];
    private MeshGpu[] elementMeshes;
    private MeshGpu[] flashMeshes;
    private final Matrix4 flashMat = new Matrix4();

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
    /** The visual holder node (bursts hang under it with plain GL locals). */
    public SceneNode holderNode() {
        return holder;
    }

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
            slot.builtBoltKind = -1;
            if (slot.node != null) {
                slot.node.visible = false;
            }
        }
        for (FlashSlot flash : flashes) {
            if (flash != null) {
                flash.active = false;
                if (flash.node != null) {
                    flash.node.visible = false;
                }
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
                         float fortifyAttack, float blind,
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
        slot.fortifyAttack = fortifyAttack;
        slot.blind = blind;
        slot.shooterPlaced = shooterPlaced;
        slot.weapon = weapon;
        slot.ammo = ammo;
        slot.bolt = false;
        slot.visualYForward = ammo != null && ammo.model != null && !ammo.model.isEmpty();
        slot.spell = null;
        slot.mgefs = null;
        slot.casterWillpower = 0f;
        slot.casterLuck = 0f;
        slot.casterFatigueTerm = 1f;
        slot.casterUncappedChance = 100f;
        slot.builtBoltKind = -1;
        ensureNode(slot);
        ensureVisual(slot, ammo);
        orient(slot);
        slot.node.visible = !slot.node.children.isEmpty();
        activeCount++;
        return true;
    }

    /**
     * Launch one spell bolt: gravity-free flight carrying the spell's
     * effect lines and the caster snapshot frozen at cast time. The
     * visual is a procedural glow octahedron tinted by the first
     * line's element. False when no slot is free.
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
        slot.fortifyAttack = 0f;
        slot.blind = 0f;
        slot.shooterPlaced = shooterPlaced;
        slot.weapon = null;
        slot.ammo = null;
        slot.bolt = true;
        slot.visualYForward = false;
        slot.spell = spell;
        slot.mgefs = mgefs;
        slot.casterWillpower = casterWillpower;
        slot.casterLuck = casterLuck;
        slot.casterFatigueTerm = casterFatigueTerm;
        slot.casterUncappedChance = casterUncappedChance;
        slot.element = spellElement(spell);
        ensureNode(slot);
        ensureBoltVisual(slot);
        orient(slot);
        slot.node.visible = true;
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
            boolean skipShooter = false;
            if (slot.shooterPlaced != null) {
                // Skip the shooter while the arrow starts inside his hit
                // box, however far that box reaches past the bow.
                box.inf();
                slot.shooterPlaced.collectAabb(box);
                skipShooter = box.isValid() && x0 >= box.min.x && x0 <= box.max.x
                    && y0 >= box.min.y && y0 <= box.max.y && z0 >= box.min.z && z0 <= box.max.z;
            }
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
                // Exact interpolated hit point (GL): bolt splash centers
                // here upstream (projectilemanager.cpp:598 hit position,
                // spellcasting.cpp:96-97 splash range center @ f4bec41).
                float hitX = slot.px;
                float hitY = slot.py;
                float hitZ = slot.pz;
                // The mannequin accounts the spent projectile into the
                // victim store on a connected hit (combat.cpp:296-302
                // @ f4bec41); the slot despawns below with no ground drop
                // (projectilemanager.cpp:569-572,636-641 @ f4bec41).
                resolveActorHit(slot, mannequin, rng, hitPlaced, hitPlayer, hitX, hitY, hitZ);
                if (slot.bolt) {
                    spawnFlash(slot.px, slot.py, slot.pz, slot.element);
                    forwardBurst(slot);
                }
                despawn(slot);
            } else if (hasWorld) {
                slot.px = x0 + segDx * fWorld;
                slot.py = y0 + segDy * fWorld;
                slot.pz = z0 + segDz * fWorld;
                slot.pathLength += segLen * fWorld;
                if (slot.bolt) {
                    boltCaster.willpower = slot.casterWillpower;
                    boltCaster.luck = slot.casterLuck;
                    boltCaster.fatigueTerm = slot.casterFatigueTerm;
                    boltCaster.uncappedChance = slot.casterUncappedChance;
                    mannequin.spellExplodeAt(slot.px, slot.py, slot.pz, slot.spell, slot.mgefs,
                        boltCaster, slot.shooterPlaced == null, slot.shooterPlaced);
                    spawnFlash(slot.px, slot.py, slot.pz, slot.element);
                    forwardBurst(slot);
                } else {
                    // OpenMW combat.cpp:265 @ f4bec41: no valid victim, bow still wears.
                    mannequin.projectileWorldWear(slot.shooterPlaced == null, slot.shooterPlaced, slot.weapon);
                }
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
        stepFlashes(dt);
    }

    /**
     * Impact dispatch at the interpolated hit point: GL coords in
     * {@code hitX/hitY/hitZ}, captured by the step sweep. Bolt
     * splash centers on it; arrow resolution ignores it.
     */
    private void resolveActorHit(Slot slot, NpcMannequin mannequin, Random rng,
                                 SceneNode hitPlaced, boolean hitPlayer,
                                 float hitX, float hitY, float hitZ) {
        if (slot.bolt) {
            // No hit roll, armor, or block: the cast roll already
            // happened; resistance rolled at application is the armor.
            boltCaster.willpower = slot.casterWillpower;
            boltCaster.luck = slot.casterLuck;
            boltCaster.fatigueTerm = slot.casterFatigueTerm;
            boltCaster.uncappedChance = slot.casterUncappedChance;
            if (hitPlayer) {
                mannequin.spellHitPlayer(slot.spell, slot.mgefs, boltCaster, slot.shooterPlaced,
                    hitX, hitY, hitZ);
            } else if (hitPlaced != null) {
                mannequin.spellStrike(hitPlaced, slot.spell, slot.mgefs, boltCaster,
                    slot.shooterPlaced == null, slot.shooterPlaced, hitX, hitY, hitZ);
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
        attacker.fortifyAttack = slot.fortifyAttack;
        attacker.blind = slot.blind;
        attacker.hasWeapon = slot.weapon != null;
        attacker.weaponFlags = slot.weapon != null ? slot.weapon.weaponFlags : 0;
        attacker.weaponEnchanted = slot.weapon != null && slot.weapon.enchantId != null
            && !slot.weapon.enchantId.isEmpty();
        if (hitPlayer) {
            mannequin.rangedHitPlayer(attacker, slot.rawDamage, rng, slot.shooterPlaced, slot.ammo, slot.weapon);
        } else if (hitPlaced != null) {
            CombatRules.Strike strike = mannequin.rangedStrike(hitPlaced, attacker, slot.rawDamage, rng,
                slot.shooterPlaced == null, slot.ammo, slot.shooterPlaced, slot.weapon);
            if (strike != null && strike.hit && slot.shooterPlaced == null && slot.weapon != null) {
                // OpenMW combat.cpp:292 @ f4bec41: projectile enchantments fire free.
                mannequin.applyWeaponEnchantByPlayer(hitPlaced, slot.weapon, true);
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
        flightBasis(slot.vx, slot.vy, slot.vz, slot.visualYForward, fwd, xAxis, yAxis, zAxis);
        posVec.set(slot.px, slot.py, slot.pz);
        setBasisColumns(mat, xAxis, yAxis, zAxis, posVec);
        slot.node.local.set(mat);
        slot.node.moved = true;
        slot.node.boundAround(slot.px, slot.py, slot.pz, VISUAL_RADIUS);
    }

    /**
     * Write {@code x}/{@code y}/{@code z} as matrix COLUMNS plus the
     * translation, in libGDX's column-major {@code val} layout.
     * Matrix4.set(xAxis, yAxis, zAxis, pos) instead stores the axes as
     * rows, which transposes the rotation: the arrow tip then lands on
     * (x.y, y.y, z.y) instead of the velocity, aiming left or right
     * depending on the facing (the reported bug).
     */
    static void setBasisColumns(Matrix4 mat, Vector3 x, Vector3 y, Vector3 z, Vector3 pos) {
        float[] v = mat.val;
        v[0] = x.x;
        v[1] = x.y;
        v[2] = x.z;
        v[3] = 0f;
        v[4] = y.x;
        v[5] = y.y;
        v[6] = y.z;
        v[7] = 0f;
        v[8] = z.x;
        v[9] = z.y;
        v[10] = z.z;
        v[11] = 0f;
        v[12] = pos.x;
        v[13] = pos.y;
        v[14] = pos.z;
        v[15] = 1f;
    }

    /**
     * Orthonormal flight basis with the visual's forward axis along the
     * velocity. Raw ammo meshes are unconverted NIF space: the tip sits
     * at local +Y (iron arrow tip vertex at raw y=+2.63, the far
     * fletching end at y=-58.81), so +Y maps to the velocity. Spell
     * bolts are procedural and point local -Z along the velocity.
     * {@code fwd} is caller scratch for the normalized velocity.
     */
    static void flightBasis(float vx, float vy, float vz, boolean yForward,
                            Vector3 fwd, Vector3 xOut, Vector3 yOut, Vector3 zOut) {
        fwd.set(vx, vy, vz);
        if (fwd.len2() < 1e-12f) {
            fwd.set(0f, 0f, -1f);
        } else {
            fwd.nor();
        }
        if (yForward) {
            yOut.set(fwd);
            xOut.set(0f, 1f, 0f).crs(yOut);
            if (xOut.len2() < 1e-12f) {
                xOut.set(1f, 0f, 0f).crs(yOut);
            }
            xOut.nor();
            zOut.set(xOut).crs(yOut);
        } else {
            zOut.set(-fwd.x, -fwd.y, -fwd.z);
            xOut.set(0f, 1f, 0f).crs(zOut);
            if (xOut.len2() < 1e-12f) {
                xOut.set(1f, 0f, 0f).crs(zOut);
            }
            xOut.nor();
            yOut.set(zOut).crs(xOut);
        }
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

    /** Glow element index for one effect kind: 0 fire, 1 frost, 2 shock, 3 poison/disease, 4 other. */
    public static int elementIndex(int effectId) {
        switch (effectId) {
            case 14:
                return 0;
            case 16:
                return 1;
            case 15:
                return 2;
            case 23:
            case 27:
                return 3;
            default:
                return 4;
        }
    }

    /** Glow element of a spell's first effect line; 4 when it has none. */
    public static int spellElement(EsmSpell spell) {
        if (spell == null || spell.effects.isEmpty()) {
            return 4;
        }
        EsmEffect first = spell.effects.get(0);
        return first == null ? 4 : elementIndex(first.effectId);
    }

    /** One shared glow octahedron per element, built lazily on the GL thread. */
    private MeshGpu elementMesh(int kind) {
        return glowMesh(kind, false);
    }

    /** Unit glow octahedron for flashes; scaled by the flash animation, never the bolt size. */
    private MeshGpu flashMesh(int kind) {
        return glowMesh(kind, true);
    }

    private MeshGpu glowMesh(int kind, boolean unit) {
        MeshGpu[] cache = unit ? flashMeshes : elementMeshes;
        if (cache == null) {
            cache = new MeshGpu[ELEMENT_COLORS.length];
            if (unit) {
                flashMeshes = cache;
            } else {
                elementMeshes = cache;
            }
        }
        int k = kind >= 0 && kind < ELEMENT_COLORS.length ? kind : ELEMENT_COLORS.length - 1;
        MeshGpu mesh = cache[k];
        if (mesh != null) {
            return mesh;
        }
        float[][] pts = unit
            ? new float[][]{{0f, 0f, -1f}, {0f, 0f, 1f}, {1f, 0f, 0f}, {-1f, 0f, 0f}, {0f, 1f, 0f}, {0f, -1f, 0f}}
            : new float[][]{{0f, 0f, -16f}, {0f, 0f, 12f}, {3f, 0f, 0f}, {-3f, 0f, 0f}, {0f, 3f, 0f}, {0f, -3f, 0f}};
        int[][] tris = {
            {0, 2, 4}, {0, 4, 3}, {0, 3, 5}, {0, 5, 2},
            {1, 4, 2}, {1, 3, 4}, {1, 5, 3}, {1, 2, 5},
        };
        float[] v = new float[pts.length * MeshGpu.STRIDE_FLOATS];
        float[] rgb = ELEMENT_COLORS[k];
        for (int i = 0; i < pts.length; i++) {
            int o = i * MeshGpu.STRIDE_FLOATS;
            v[o] = pts[i][0];
            v[o + 1] = pts[i][1];
            v[o + 2] = pts[i][2];
            v[o + 5] = 1f;
            v[o + 8] = rgb[0];
            v[o + 9] = rgb[1];
            v[o + 10] = rgb[2];
            v[o + 11] = 1f;
        }
        short[] idx = new short[tris.length * 3];
        for (int i = 0; i < tris.length; i++) {
            for (int j = 0; j < 3; j++) {
                idx[i * 3 + j] = (short) tris[i][j];
            }
        }
        mesh = new MeshGpu(v, idx);
        int white = GpuCache.whiteId();
        mesh.baseTex = white;
        mesh.darkTex = white;
        mesh.detailTex = white;
        mesh.glowTex = white;
        mesh.textureId = white;
        mesh.colorMode = MeshGpu.COLOR_EMISSION;
        mesh.ambient[0] = mesh.ambient[1] = mesh.ambient[2] = 0f;
        mesh.diffuse[0] = mesh.diffuse[1] = mesh.diffuse[2] = 0f;
        mesh.alphaBlend = true;
        mesh.blendSrc = GL20.GL_SRC_ALPHA;
        mesh.blendDst = GL20.GL_ONE;
        mesh.depthWrite = false;
        mesh.cull = false;
        mesh.noSorter = true;
        cache[k] = mesh;
        return mesh;
    }

    private void ensureBoltVisual(Slot slot) {
        if (slot.builtBoltKind == slot.element && !slot.node.children.isEmpty()) {
            return;
        }
        slot.builtBoltKind = slot.element;
        for (int i = slot.node.children.size() - 1; i >= 0; i--) {
            slot.node.children.get(i).removeFromParent();
        }
        SceneNode bolt = new SceneNode();
        bolt.name = "bolt";
        bolt.meshes.add(new MeshInstance(elementMesh(slot.element)));
        slot.node.addChild(bolt);
    }

    /** Show one glow flash at a GL point for {@link #FLASH_SECONDS}. Reuses the oldest slot when full. */
    public void spawnFlash(float px, float py, float pz, int element) {
        spawnGlow(px, py, pz, element, FLASH_SECONDS, false);
    }

    /** Small grey puff for a failed cast chance roll: shorter and dimmer than a real flash. */
    public void spawnFizzle(float px, float py, float pz) {
        spawnGlow(px, py, pz, FIZZLE_KIND, 0.18f, true);
    }

    private void spawnGlow(float px, float py, float pz, int element, float life, boolean fizzle) {
        if (holder == null) {
            return;
        }
        ensureFlashes();
        FlashSlot flash = null;
        for (FlashSlot candidate : flashes) {
            if (!candidate.active) {
                flash = candidate;
                break;
            }
        }
        if (flash == null) {
            flash = flashes[0];
            for (FlashSlot candidate : flashes) {
                if (candidate.age > flash.age) {
                    flash = candidate;
                }
            }
        }
        int kind = element >= 0 && element < ELEMENT_COLORS.length ? element : ELEMENT_COLORS.length - 1;
        flash.node.meshes.clear();
        flash.node.meshes.add(flash.instances[kind]);
        flash.active = true;
        flash.age = 0f;
        flash.life = life;
        flash.fizzle = fizzle;
        flash.px = px;
        flash.py = py;
        flash.pz = pz;
        flash.node.visible = true;
        placeFlash(flash, fizzle ? 3f : 6f);
        flash.node.boundAround(px, py, pz, VISUAL_RADIUS);
        flash.node.moved = true;
    }

    private void ensureFlashes() {
        if (flashes[0] != null) {
            return;
        }
        for (int i = 0; i < flashes.length; i++) {
            FlashSlot flash = new FlashSlot();
            flash.node = new SceneNode();
            flash.node.name = "flash";
            flash.node.visible = false;
            flash.instances = new MeshInstance[ELEMENT_COLORS.length];
            for (int k = 0; k < ELEMENT_COLORS.length; k++) {
                flash.instances[k] = new MeshInstance(flashMesh(k));
            }
            holder.addChild(flash.node);
            flashes[i] = flash;
        }
    }

    private void placeFlash(FlashSlot flash, float scale) {
        flashMat.idt().translate(flash.px, flash.py, flash.pz).scale(scale, scale, scale);
        flash.node.local.set(flashMat);
        flash.node.moved = true;
    }

    private void stepFlashes(float dt) {
        for (FlashSlot flash : flashes) {
            if (flash == null || !flash.active) {
                continue;
            }
            flash.age += dt;
            float t = flash.age / flash.life;
            if (t >= 1f) {
                flash.active = false;
                flash.node.visible = false;
                flash.node.boundAround(0f, -100000f, 0f, 1f);
                flash.node.moved = true;
                continue;
            }
            float scale = flash.fizzle ? 3f + 7f * t : 6f + 30f * t;
            if (t > 0.7f) {
                scale *= 1f - (t - 0.7f) / 0.3f * 0.6f;
            }
            placeFlash(flash, scale);
        }
    }
}
