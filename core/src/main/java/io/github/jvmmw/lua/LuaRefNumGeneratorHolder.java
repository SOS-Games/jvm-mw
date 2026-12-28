package io.github.jvmmw.lua;

import io.github.jvmmw.esm.ItemRefNum;

/**
 * App-owned holder for the generated-refnum counter: the single
 * mutable {@link ItemRefNum.Generator} that mints refined identities
 * for placed/generated objects (upstream {@code PtrRegistry::
 * mLastGenerated}, ptrregistry.hpp:73 @ f4bec41, written to the LUAM
 * {@code _lastGeneratedRef} slot at luamanagerimp.cpp:733 @ f4bec41
 * and restored at :751-754 via {@code setLastGeneratedRefNum},
 * ptrregistry.hpp:31 @ f4bec41).
 *
 * <p>{@link LuaGameHost} owns no generator (Batch BC slots only):
 * it offers the loaded slot to the registered seeder and re-emits
 * the live supplier value on save. This holder is that owner. The
 * integrator creates one holder, registers it, and mints through
 * it, e.g. in {@code JvmMwApp} next to the other LuaGameHost seam
 * registrations (JvmMwApp.java:8514-8522, before {@code init()}):
 * <pre>{@code
 * LuaRefNumGeneratorHolder refNums = new LuaRefNumGeneratorHolder();
 * luaHost.setLastGeneratedRefGenerator(refNums);
 * // minting, main thread:
 * ItemRefNum fresh = refNums.next();
 * // or via the existing per-unit API:
 * unit.getOrAssignRefNum(refNums.generator());
 * }</pre>
 * Without that registration the holder is inert and save/load keep
 * the Batch BC held-slot behaviour byte-identically (no live slot
 * is emitted, exactly the pre-slot {@code global}/{@code local}
 * shape).</p>
 *
 * <p><b>Thread confinement:</b> main (game) thread only, like the
 * {@link LuaGameHost} dispatch that calls {@link #seed} /
 * {@link #lastAssigned} under its lock. The underlying
 * {@link ItemRefNum.Generator} is a plain mutable counter; this
 * holder adds no synchronization. Do not call concurrently.</p>
 *
 * <p><b>Fail-open unseeded state:</b> a fresh (or cleared) holder
 * holds no generator and invents no seed: {@link #lastAssigned()}
 * and {@link #generator()} report {@code null} (absent — safe as
 * the {@link LuaGameHost} supplier, which then falls back to its
 * held slot), and {@link #next()} throws
 * {@link IllegalStateException} instead of silently restarting the
 * counter at the unset value. Seed first (normally via
 * {@link LuaGameHost#loadAll} calling {@link #seed}).</p>
 */
public final class LuaRefNumGeneratorHolder {

    private ItemRefNum.Generator generator;

    /** Unseeded: {@link #isSeeded()} is false until {@link #seed} is called. */
    public LuaRefNumGeneratorHolder() {
    }

    /**
     * Replace-semantics seed: discards any current counter and
     * starts a fresh {@link ItemRefNum.Generator} at {@code ref}
     * (upstream {@code setLastGeneratedRefNum}, ptrregistry.hpp:31
     * @ f4bec41; {@code LuaGameHost.loadAll} invokes this with the
     * validated {@code _lastGeneratedRef} slot,
     * luamanagerimp.cpp:751-754 @ f4bec41). {@code null} clears to
     * the unseeded state. A ref with a content file is refused with
     * {@link IllegalArgumentException} (generated refs always carry
     * a negative content file; the host already filters such slots
     * before seeding, so this only guards direct callers) and the
     * current state is left untouched.
     */
    public void seed(ItemRefNum ref) {
        if (ref == null) {
            generator = null;
            return;
        }
        if (ref.hasContentFile()) {
            throw new IllegalArgumentException(
                    "generated refnum seed must not carry a content file: " + ref.index + "/" + ref.contentFile);
        }
        generator = new ItemRefNum.Generator(ref);
    }

    /** Drop the counter back to the unseeded state (as {@code seed(null)}). */
    public void clear() {
        generator = null;
    }

    /** True once {@link #seed} has installed a counter. */
    public boolean isSeeded() {
        return generator != null;
    }

    /**
     * The live counter for existing minting call sites
     * ({@code ItemUnit.getOrAssignRefNum(generator)}), or
     * {@code null} while unseeded. Callers must null-check before
     * use; prefer {@link #next()} / {@link #getOrAssign} when
     * minting directly through this holder.
     */
    public ItemRefNum.Generator generator() {
        return generator;
    }

    /**
     * The last assigned generated ref, or {@code null} while
     * unseeded (absent, never an invented value). Suitable as the
     * {@link LuaGameHost} last-generated-ref supplier: the host
     * treats {@code null} as "no live value" and falls back to its
     * held slot.
     */
    public ItemRefNum lastAssigned() {
        return generator == null ? null : generator.lastAssigned();
    }

    /**
     * Mint and return the next generated ref (counter part of
     * upstream {@code getOrAssignRefNum}, cellref.cpp:43-67
     * @ f4bec41).
     *
     * @throws IllegalStateException while unseeded: no seed is
     *         invented, so the caller must {@link #seed} first
     *         (in practice {@code LuaGameHost.loadAll} does).
     */
    public ItemRefNum next() {
        if (generator == null) {
            throw new IllegalStateException(
                    "LuaRefNumGeneratorHolder is unseeded; seed it (LuaGameHost.loadAll) before minting");
        }
        return generator.getOrAssign(ItemRefNum.UNSET);
    }

    /**
     * Holder-native form of {@code ItemUnit.getOrAssignRefNum}:
     * a set {@code current} returns as-is without advancing the
     * counter (and without needing a seed); an unset (or
     * {@code null}) current draws {@link #next()}.
     */
    public ItemRefNum getOrAssign(ItemRefNum current) {
        if (current != null && current.isSet()) {
            return current;
        }
        return next();
    }
}
