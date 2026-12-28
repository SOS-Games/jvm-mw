/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;

import io.github.jvmmw.esm.ContainerStore;
import io.github.jvmmw.esm.ItemStoreFill;
import io.github.jvmmw.esm.ItemUnit;
import io.github.jvmmw.nif.KfFile;
import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiKeyframeData;
import io.github.jvmmw.nif.NifFile;
import io.github.jvmmw.resource.TestData;
import io.github.jvmmw.resource.TexturePaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * E on a chest: play the lid open/close animation if the file has those
 * clips. No loot window; a second E is the dismiss.
 */
public final class ContainerOpen {
    public static final class Hit {
        public final Placed container;
        public final float dist;

        Hit(Placed container, float dist) {
            this.container = container;
            this.dist = dist;
        }
    }

    public static final class Placed {
        public final SceneNode node;
        public final String refId;
        /** Retained placement identity for scripted activation (interpretercontext.cpp:440-459 @ f4bec41). */
        public io.github.jvmmw.esm.CellRef cellRef;
        public final KfFile kf;
        /** Template contents copied from the record; the store fills from these on first open. */
        final List<io.github.jvmmw.esm.EsmObject.ContItem> template = new ArrayList<>();
        /** Per-unit store behind this placement (filled lazily via {@link #ensureFilled}). */
        public final ContainerStore store;
        private boolean filled;
        /** CONT record flags captured at placement; the respawn pass gates on the Respawn bit. */
        int containerFlags;
        /** True for pickpocket panes over a shared actor store: a reset must never discard it. */
        private final boolean sharedStore;
        /** Loot pane heading. Empty shows "Container"; corpses carry the actor name. */
        public String title = "";
        /** Corpse loot owner record id (the dead actor); empty for containers. */
        public String ownerId = "";
        final Map<String, SceneNode> bones = new HashMap<>();
        final List<Bind> bindings = new ArrayList<>();
        /** Morph meshes on the dynamic per-placement copies (batch next23 slice 4). */
        final List<MorphMesh> morphMeshes = new ArrayList<>();
        KfFile.IdleLoop playing;
        boolean moving;
        boolean opened;
        boolean closing;

        Placed(SceneNode node, String refId, KfFile kf) {
            this(node, refId, kf, null);
        }

        Placed(SceneNode node, String refId, KfFile kf, ContainerStore sharedStore) {
            this.node = node;
            this.refId = refId;
            this.kf = kf;
            this.sharedStore = sharedStore != null;
            if (sharedStore != null) {
                this.store = sharedStore;
                this.filled = true;
            } else {
                this.store = new ContainerStore(false);
            }
            index(node);
        }

        /**
         * Fill the store from the template contents once, folding
         * stackables and gold. Direct entry construction (not
         * ItemStoreFill) so leveled ids keep today's contents exactly.
         */
        public void ensureFilled(java.util.function.Function<String, io.github.jvmmw.esm.EsmObject> resolver,
                                 ContainerStore.EnchantChargeOf maxChargeOf) {
            if (filled) {
                return;
            }
            filled = true;
            fillDirect(template, resolver, maxChargeOf);
        }

        /** The direct fill loop shared by {@link #ensureFilled} and {@link #resetStore}. */
        private void fillDirect(java.util.List<io.github.jvmmw.esm.EsmObject.ContItem> items,
                                java.util.function.Function<String, io.github.jvmmw.esm.EsmObject> resolver,
                                ContainerStore.EnchantChargeOf maxChargeOf) {
            for (io.github.jvmmw.esm.EsmObject.ContItem item : items) {
                String id = item.item.toLowerCase(Locale.ROOT);
                ItemUnit proto = new ItemUnit(id, resolver == null ? null : resolver.apply(id), item.count);
                store.add(proto, item.count, maxChargeOf);
            }
        }

        /**
         * Whether the store has been filled from the template. This is
         * the Java "touched" signal for the respawn pass: filled flips
         * on the first loot open (the production ensureFilled call),
         * where upstream tracks custom-data presence
         * (container.cpp:101 @ f4bec41). Java has no finer signal.
         */
        public boolean isFilled() {
            return filled;
        }

        /**
         * Batch BE W1: discard the live store and refill it from the
         * template verbatim, as fresh copies
         * ({@code ContainerRespawnRules.resetPlan}), through the same
         * direct fill the first open used. The Java analogue of
         * clearing custom data (container.cpp:105 @ f4bec41;
         * upstream script removal at :104 has no Java surface yet).
         * The store object keeps its identity: clear() zeroes the
         * live counts (zero-count entries stay, as OpenMW retains
         * them) and the refill appends fresh stacks, so liveEntries()
         * reads exactly the template. Shared actor stores
         * (pickpocket panes) refuse: returns false and changes
         * nothing. An unfilled placement resets to its template
         * contents; the pass gates on {@link #isFilled()} so it
         * never does this itself.
         */
        public boolean resetStore(java.util.function.Function<String, io.github.jvmmw.esm.EsmObject> resolver,
                                  ContainerStore.EnchantChargeOf maxChargeOf) {
            if (sharedStore) {
                return false;
            }
            store.clear();
            filled = true;
            fillDirect(io.github.jvmmw.save.ContainerRespawnRules.resetPlan(template), resolver, maxChargeOf);
            return true;
        }

        /**
         * Fill through {@link ItemStoreFill} (containerstore.cpp:709-718
         * @ f4bec41): leveled ids roll through {@code roll}, scripted
         * items split one by one, unresolvable ids skip. The two-arg
         * overload above stays for callers without a roll function;
         * it keeps leveled ids as unresolved entries instead.
         */
        public void ensureFilled(ItemStoreFill.Resolver resolver, ItemStoreFill.LevelledRoll roll,
                                 ContainerStore.EnchantChargeOf maxChargeOf) {
            if (filled) {
                return;
            }
            filled = true;
            ItemStoreFill.fill(store, template, "", resolver, roll, maxChargeOf);
        }

        boolean hasOpen() {
            return hasOpenClip(kf);
        }

        boolean hasClose() {
            return hasCloseClip(kf);
        }

        private void index(SceneNode n) {
            if (n == null) {
                return;
            }
            if (n.name != null && !n.name.isEmpty()) {
                bones.putIfAbsent(n.name.toLowerCase(Locale.ROOT), n);
            }
            for (MeshInstance inst : n.meshes) {
                MeshGpu gpu = inst.mesh;
                if (gpu.morphTargets != null && gpu.morphKeyFrames != null
                        && gpu.morphTargets.size() == gpu.morphKeyFrames.size()) {
                    morphMeshes.add(new MorphMesh(gpu));
                }
            }
            for (SceneNode child : n.children) {
                index(child);
            }
        }
    }

    /** One morphing mesh on a placement: its dynamic copy plus rest positions. */
    static final class MorphMesh {
        final MeshGpu mesh;
        final float[] base;
        final float[] weights;

        MorphMesh(MeshGpu mesh) {
            this.mesh = mesh;
            int n = mesh.verts.length / MeshGpu.STRIDE_FLOATS;
            base = new float[n * 3];
            for (int i = 0; i < n; i++) {
                int o = i * MeshGpu.STRIDE_FLOATS;
                base[i * 3] = mesh.verts[o];
                base[i * 3 + 1] = mesh.verts[o + 1];
                base[i * 3 + 2] = mesh.verts[o + 2];
            }
            weights = new float[mesh.morphTargets.size()];
        }
    }

    private static final class Bind {
        final SceneNode node;
        final Matrix4 rest = new Matrix4();
        final NiKeyframeController controller;
        final NiKeyframeData data;

        Bind(SceneNode node, NiKeyframeController controller, NiKeyframeData data) {
            this.node = node;
            this.controller = controller;
            this.data = data;
        }
    }

    public final List<Placed> containers = new ArrayList<>();
    private final Map<String, KfFile> kfs = new HashMap<>();
    private final Ray ray = new Ray();
    private final BoundingBox box = new BoundingBox();
    private final Vector3 hit = new Vector3();
    private final Vector3 tmp = new Vector3();
    private final Vector3 tmpS = new Vector3();
    private final Quaternion tmpQ = new Quaternion();
    private final Quaternion tmpQ2 = new Quaternion();
    private final Quaternion tmpQ3 = new Quaternion();

    public void clear() {
        for (Placed c : containers) {
            for (MorphMesh mm : c.morphMeshes) {
                mm.mesh.dispose();
            }
        }
        containers.clear();
    }

    /**
     * Give every morph mesh under {@code root} its own dynamic copy
     * before placement (template sharing would morph every clone).
     * Call before {@link #add}.
     */
    public static void makeMorphDynamic(SceneNode root) {
        if (root == null) {
            return;
        }
        for (int i = root.meshes.size() - 1; i >= 0; i--) {
            MeshInstance inst = root.meshes.get(i);
            if (inst.mesh.morphTargets != null) {
                MeshInstance copy = new MeshInstance(inst.mesh.dynamicCopy());
                copy.frontClockwise = inst.frontClockwise;
                root.meshes.set(i, copy);
            }
        }
        for (SceneNode child : root.children) {
            makeMorphDynamic(child);
        }
    }

    /**
     * Morph vertex blend (nifosg/controller.cpp:259-286 @ f4bec41):
     * absolute targets {@code out = base + sum w*(t-base)}, relative
     * targets {@code out = base + sum w*t}. Any gate mismatch
     * returns a copy of base unchanged (batch next23 slice 4 test
     * contract); null base returns null.
     */
    public static float[] blendMorph(float[] base, List<float[]> targets, float[] weights,
            boolean relative) {
        if (base == null) {
            return null;
        }
        if (targets == null || weights == null || targets.isEmpty()
                || weights.length != targets.size()) {
            return base.clone();
        }
        for (float[] target : targets) {
            if (target == null || target.length != base.length) {
                return base.clone();
            }
        }
        float[] out = new float[base.length];
        System.arraycopy(base, 0, out, 0, base.length);
        for (int m = 0; m < targets.size(); m++) {
            float w = weights[m];
            if (w == 0f) {
                continue;
            }
            float[] target = targets.get(m);
            if (relative) {
                for (int v = 0; v < out.length; v++) {
                    out[v] += w * target[v];
                }
            } else {
                for (int v = 0; v < out.length; v++) {
                    out[v] += w * (target[v] - base[v]);
                }
            }
        }
        return out;
    }

    public Placed add(SceneNode node, String refId, String model,
        List<io.github.jvmmw.esm.EsmObject.ContItem> contents) {
        KfFile kf = loadKf(model);
        Placed placed = new Placed(node, refId, kf);
        if (contents != null) {
            for (io.github.jvmmw.esm.EsmObject.ContItem item : contents) {
                placed.template.add(new io.github.jvmmw.esm.EsmObject.ContItem(item.item, item.count));
            }
        }
        containers.add(placed);
        return placed;
    }

    /**
     * A dead NPC's loot holder: no lid animation (null kf), never registered
     * in {@link #containers}. Taking mutates the contents copy, so reopening
     * the corpse shows what remains.
     */
    public static Placed corpse(SceneNode node, String refId, String title,
        List<io.github.jvmmw.esm.EsmObject.ContItem> contents) {
        Placed placed = new Placed(node, refId, null);
        placed.title = title == null ? "" : title;
        placed.ownerId = refId == null ? "" : refId;
        if (contents != null) {
            for (io.github.jvmmw.esm.EsmObject.ContItem item : contents) {
                placed.template.add(new io.github.jvmmw.esm.EsmObject.ContItem(item.item, item.count));
            }
        }
        return placed;
    }

    /**
     * Living-NPC pickpocket pane over the victim's live inventory
     * store (pickpocketitemmodel.cpp @ f4bec41): takes remove from
     * the actor directly, never a template copy.
     */
    public static Placed pickpocket(SceneNode node, String refId, String title,
                                    ContainerStore sharedStore) {
        Placed placed = new Placed(node, refId, null, sharedStore);
        placed.title = title == null ? "" : title;
        return placed;
    }

    /** Move one live entry out whole. Returns the taken units. */
    public static List<ItemUnit> take(Placed placed, int index) {
        return take(placed, index, Integer.MAX_VALUE);
    }

    /**
     * Move up to {@code count} units out of the live entry at
     * {@code index} (live-entry order). The count is clamped to what
     * the entry holds; a non-positive count takes nothing.
     */
    public static List<ItemUnit> take(Placed placed, int index, int count) {
        List<ItemUnit> taken = new ArrayList<>();
        if (placed == null || count <= 0) {
            return taken;
        }
        List<ItemUnit> live = placed.store.liveEntries();
        if (index < 0 || index >= live.size()) {
            return taken;
        }
        return take(placed, live.get(index), count);
    }

    /**
     * Move up to {@code count} units out of one store entry. A full
     * take hands over the entry itself; a partial take leaves the
     * remainder and hands over a copy with the taken count.
     */
    public static List<ItemUnit> take(Placed placed, ItemUnit entry, int count) {
        List<ItemUnit> taken = new ArrayList<>();
        if (placed == null || entry == null || count <= 0) {
            return taken;
        }
        int signed = entry.getCount(false);
        int abs = Math.abs(signed);
        int n = Math.min(count, abs);
        if (n <= 0) {
            return taken;
        }
        if (n >= abs) {
            // Hand over a copy: the store entry itself stays behind at
            // count zero (restoring its count would resurrect it live).
            ItemUnit copy = entry.copy();
            copy.setCount(signed);
            placed.store.remove(entry, abs);
            taken.add(copy);
        } else {
            placed.store.remove(entry, n);
            ItemUnit copy = entry.copy();
            copy.setCount(signed < 0 ? -n : n);
            taken.add(copy);
        }
        return taken;
    }

    /**
     * Put units back into the container through the store add arm
     * (stacking merge, gold folding). A non-positive count or an
     * empty record id changes nothing.
     */
    public static void putBack(Placed placed, ItemUnit unit, int count,
                               ContainerStore.EnchantChargeOf maxChargeOf) {
        if (placed == null || unit == null || unit.recordId == null || unit.recordId.isEmpty() || count <= 0) {
            return;
        }
        placed.store.add(unit, count, maxChargeOf);
    }

    /** Move every live entry out whole. Returns the taken units. */
    public static List<ItemUnit> takeAll(Placed placed) {
        List<ItemUnit> taken = new ArrayList<>();
        if (placed == null) {
            return taken;
        }
        for (ItemUnit entry : new ArrayList<>(placed.store.liveEntries())) {
            taken.addAll(take(placed, entry, Integer.MAX_VALUE));
        }
        return taken;
    }

    /**
     * Batch BE W1 cell-load container respawn pass, over the pure
     * rules in {@code ContainerRespawnRules} (Batch BD) and the
     * Batch BA live stamp. Upstream (@ f4bec41): when the cell is
     * due (cellstore.cpp:1225), stamp once first (:1227), then
     * respawn every container (:1228-1233); per container, only a
     * respawn-flagged (container.cpp:98) and touched (:101) one
     * resets (:104-105). Java shape: flagged means
     * {@code Placed.containerFlags} carries the Respawn bit;
     * touched means {@link Placed#isFilled()} (filled on first loot
     * open; no finer signal exists — see {@link Placed#resetStore}).
     * Script removal (:104) has no Java surface and is skipped.
     * The stamp is recorded once, before the loop, even when no
     * container qualifies.
     *
     * <p>Fail-open: a null list, state, or cell key, or a state
     * that is not due (unseeded/absent RESP), resets nothing and
     * stamps nothing — byte-identical to no pass. Returns the
     * number of containers reset.
     */
    public static int runRespawnPass(List<Placed> placed,
                                     io.github.jvmmw.save.CellRespawnState state, String cellKey,
                                     float nowHour, int nowDay, int monthsToRespawn,
                                     java.util.function.Function<String, io.github.jvmmw.esm.EsmObject> resolver,
                                     ContainerStore.EnchantChargeOf maxChargeOf) {
        if (placed == null || state == null || cellKey == null) {
            return 0;
        }
        if (!io.github.jvmmw.save.ContainerRespawnRules.shouldRespawn(
                state, cellKey, nowHour, nowDay, monthsToRespawn)) {
            return 0;
        }
        io.github.jvmmw.save.ContainerRespawnRules.applyAfterReset(
            state, cellKey, nowHour, nowDay);
        int reset = 0;
        for (Placed p : placed) {
            if (p != null && !p.sharedStore
                    && io.github.jvmmw.save.ContainerRespawnRules.isRespawnFlagged(p.containerFlags)
                    && p.filled && p.resetStore(resolver, maxChargeOf)) {
                reset++;
            }
        }
        return reset;
    }

    public int withOpen() {
        int n = 0;
        for (Placed c : containers) {
            if (c.hasOpen()) {
                n++;
            }
        }
        return n;
    }

    /**
     * Clip selection seam: chest lids, sack morphs, and basket flaps all
     * use the same {@code containeropen} / {@code containerclose} groups
     * (start/stop text keys) in their extra-data KF, so one lookup serves
     * every container kind. A null KF or a KF without the group selects
     * no clip, and the container simply opens its loot pane unanimated.
     */
    static KfFile.IdleLoop clipLoop(KfFile kf, String group) {
        return kf == null ? null : kf.play(group, "start", "stop", false);
    }

    static boolean hasOpenClip(KfFile kf) {
        return clipLoop(kf, "containeropen") != null;
    }

    static boolean hasCloseClip(KfFile kf) {
        return clipLoop(kf, "containerclose") != null;
    }

    public Hit nearest(Vector3 origin, Vector3 direction, float maxDist) {
        ray.set(origin, direction);
        Hit best = null;
        for (Placed c : containers) {
            box.inf();
            c.node.collectAabb(box);
            if (!box.isValid() || !Intersector.intersectRayBounds(ray, box, hit)) {
                continue;
            }
            float dist = origin.dst(hit);
            if (dist <= maxDist && (best == null || dist < best.dist)) {
                best = new Hit(c, dist);
            }
        }
        return best;
    }

    public String activate(Hit picked) {
        Placed c = picked.container;
        if (!c.hasOpen()) {
            return "cont " + c.refId + " no containeropen";
        }
        if (c.moving && c.closing) {
            return "cont " + c.refId + " busy";
        }
        if (c.opened || c.moving) {
            return close(c);
        }
        return open(c);
    }

    private String open(Placed c) {
        KfFile.IdleLoop loop = clipLoop(c.kf, "containeropen");
        if (loop == null) {
            return "cont " + c.refId + " no containeropen";
        }
        bind(c);
        c.playing = loop;
        c.moving = true;
        c.closing = false;
        c.opened = true;
        pose(c);
        return "cont " + c.refId + " containeropen";
    }

    /** Play the close animation if this container is open or opening. */
    public boolean closeAnimated(Placed c) {
        if (c == null || c.closing || (!c.opened && !c.moving)) {
            return false;
        }
        // "no containerclose" also contains the group name, so gate on
        // the clip itself before trusting the status string from close().
        if (!hasCloseClip(c.kf)) {
            return false;
        }
        return close(c).contains("containerclose");
    }

    private String close(Placed c) {
        if (!c.hasClose()) {
            return "cont " + c.refId + " no containerclose";
        }
        KfFile.IdleLoop loop = clipLoop(c.kf, "containerclose");
        if (loop == null) {
            return "cont " + c.refId + " no containerclose";
        }
        float startPoint = 0f;
        if (c.moving && c.playing != null && !c.closing) {
            float span = c.playing.stopTime - c.playing.startTime;
            float complete = span <= 0f ? 1f : (c.playing.time - c.playing.startTime) / span;
            startPoint = 1f - Math.max(0f, Math.min(1f, complete));
        }
        bind(c);
        loop.time = loop.startTime + startPoint * (loop.stopTime - loop.startTime);
        c.playing = loop;
        c.moving = true;
        c.closing = true;
        c.opened = false;
        pose(c);
        return "cont " + c.refId + " containerclose";
    }

    private void bind(Placed c) {
        if (!c.bindings.isEmpty()) {
            return;
        }
        for (KfFile.BoneTrack track : c.kf.tracks.values()) {
            SceneNode node = c.bones.get(track.bone.toLowerCase(Locale.ROOT));
            if (node == null) {
                Gdx.app.log("ContainerOpen", "missing bone " + track.bone + " on " + c.refId);
                continue;
            }
            Bind bind = new Bind(node, track.controller, track.data);
            bind.rest.set(node.local);
            c.bindings.add(bind);
        }
    }

    public void process(float dt) {
        for (Placed c : containers) {
            if (!c.moving || c.playing == null) {
                continue;
            }
            c.playing.time += dt;
            if (c.playing.time >= c.playing.stopTime) {
                c.playing.time = c.playing.stopTime;
                pose(c);
                c.moving = false;
                if (c.closing) {
                    c.opened = false;
                    c.closing = false;
                } else {
                    c.opened = true;
                }
            } else {
                pose(c);
            }
        }
    }

    private KfFile loadKf(String model) {
        String mesh = TexturePaths.normalizeMeshPath(model);
        String anim = TexturePaths.correctActorModelPath(mesh, TestData::vfsExists);
        String kfPath = TexturePaths.nifToKf(anim);
        if (!TestData.vfsExists(kfPath)) {
            return null;
        }
        KfFile kf = kfs.get(kfPath);
        if (kf != null) {
            return kf;
        }
        try {
            Path file = TestData.ensureNif(kfPath);
            NifFile nif = NifFile.parse(Files.readAllBytes(file), kfPath);
            kf = KfFile.load(nif, kfPath);
            kfs.put(kfPath, kf);
            return kf;
        } catch (Exception e) {
            Gdx.app.error("ContainerOpen", kfPath, e);
            return null;
        }
    }

    private void pose(Placed c) {
        float animTime = c.playing.time;
        for (Bind bind : c.bindings) {
            float time = bind.controller.sampleTime(animTime);
            bind.rest.getTranslation(tmp);
            bind.rest.getRotation(tmpQ, true);
            bind.rest.getScale(tmpS);
            NiKeyframeData data = bind.data;
            if (!data.rotations.empty()) {
                data.rotations.interpQuat(time, tmpQ);
            } else if (!data.xRot.empty() || !data.yRot.empty() || !data.zRot.empty()) {
                xyzQuat(data, time, tmpQ);
            }
            if (!data.translations.empty()) {
                data.translations.interpVec3(time, tmp);
            }
            if (!data.scales.empty()) {
                float sc = data.scales.interpFloat(time);
                tmpS.set(sc, sc, sc);
            }
            bind.node.local.set(tmp, tmpQ, tmpS);
        }
        // Morph weights (controller.cpp:263-275 @ f4bec41): morph 0
        // is the base shape and is skipped; weights 1.. sample the
        // kf timeline. Sacks open by morphing, chests by lid node.
        for (MorphMesh mm : c.morphMeshes) {
            java.util.Arrays.fill(mm.weights, 0f);
            for (int i = 1; i < mm.weights.length; i++) {
                mm.weights[i] = mm.mesh.morphKeyFrames.get(i).interpFloat(animTime);
            }
            float[] blended = blendMorph(mm.base, mm.mesh.morphTargets, mm.weights,
                mm.mesh.morphRelative);
            if (blended == null) {
                continue;
            }
            int n = mm.base.length / 3;
            for (int v = 0; v < n; v++) {
                int o = v * MeshGpu.STRIDE_FLOATS;
                mm.mesh.verts[o] = blended[v * 3];
                mm.mesh.verts[o + 1] = blended[v * 3 + 1];
                mm.mesh.verts[o + 2] = blended[v * 3 + 2];
            }
            mm.mesh.updateVertices(mm.mesh.verts);
        }
        c.node.moved = true;
    }

    private void xyzQuat(NiKeyframeData data, float time, Quaternion out) {
        float x = data.xRot.empty() ? 0f : data.xRot.interpFloat(time);
        float y = data.yRot.empty() ? 0f : data.yRot.interpFloat(time);
        float z = data.zRot.empty() ? 0f : data.zRot.interpFloat(time);
        tmpQ2.setFromAxisRad(1, 0, 0, x);
        tmpQ3.setFromAxisRad(0, 1, 0, y);
        Quaternion zr = new Quaternion().setFromAxisRad(0, 0, 1, z);
        switch (data.axisOrder) {
            case 1 -> out.set(tmpQ2).mul(zr).mul(tmpQ3);
            case 2 -> out.set(tmpQ3).mul(zr).mul(tmpQ2);
            case 3 -> out.set(tmpQ3).mul(tmpQ2).mul(zr);
            case 4 -> out.set(zr).mul(tmpQ2).mul(tmpQ3);
            case 5 -> out.set(zr).mul(tmpQ3).mul(tmpQ2);
            default -> out.set(tmpQ2).mul(tmpQ3).mul(zr);
        }
    }
}
