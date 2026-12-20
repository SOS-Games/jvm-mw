package io.github.jvmmw.esm;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;

import io.github.jvmmw.actor.PickpocketRules;
import io.github.jvmmw.esm.ItemModel.ItemStack;

/**
 * Pickpocket item model: randomly hides item stacks the thief cannot
 * find, refuses use and reverse pickpocket, and rolls detection on
 * take and on close. Ported from OpenMW
 * {@code apps/openmw/mwgui/pickpocketitemmodel.hpp:9-32} and
 * {@code apps/openmw/mwgui/pickpocketitemmodel.cpp:20-135 @ f4bec41}.
 * Detection arithmetic itself lives in
 * {@link io.github.jvmmw.actor.PickpocketRules} (pickpocket.cpp @ f4bec41).
 *
 * <p>Exception mapping: upstream {@code std::runtime_error} becomes
 * {@link IllegalArgumentException} with the upstream message verbatim.</p>
 *
 * <p>DIFFERS (Java seams, each flagged at its site): there is no live
 * {@code MWWorld::Ptr} pair, so the thief/victim stats arrive as an
 * {@link Inputs} snapshot taken by the caller at open time instead of
 * being re-read per roll; the source model is the caller's snapshot
 * list passed to {@link #update(List)} instead of a proxy model whose
 * {@code update()} refreshes itself; the knocked-down take delegates
 * to the conditional-true base default because no source model exists
 * here (the actual item move stays with the integrator); {@code onClose}
 * takes whether container mode is still active instead of reading the
 * window manager; the constructor also runs {@link #update(List)} so
 * {@link #visibleItems()} is valid immediately (upstream callers invoke
 * {@code update()} right after construction).</p>
 */
public final class PickpocketItemModel {
    /**
     * Thief and victim stats the detection rolls read (Agility, Luck,
     * Sneak, fatigue term per side; cf. pickpocket.cpp:22-29 @ f4bec41).
     * No knocked-down component: that state is read live per take
     * through the constructor's {@link BooleanSupplier} (cpp:106).
     */
    public record Inputs(float thiefAgility, float thiefLuck, float thiefSneak, float thiefFatigueTerm,
                         float victimAgility, float victimLuck, float victimSneak, float victimFatigueTerm) {
    }

    /**
     * Host callbacks for the calls upstream makes through the
     * MechanicsManager and WindowManager singletons. All four default
     * to empty so a null or partial listener is a no-op.
     */
    public interface Listener {
        /** commitCrime(player, actor, OT_Pickpocket, RefId(), 0, true) (cpp:98, cpp:126). */
        default void onCommitCrimePickpocket() {
        }

        /** itemTaken(player, item, actor, count, false) (cpp:113). */
        default void onItemTaken(ItemStack item, int count) {
        }

        /** skillUsageSucceeded(Sneak, Sneak_PickPocket) (cpp:132). */
        default void onSkillUsageSucceeded() {
        }

        /** removeGuiMode(GM_Container) (cpp:100, cpp:128). */
        default void onCloseContainer() {
        }
    }

    private static final Listener NO_OP_LISTENER = new Listener() {
    };

    private boolean mPickpocketDetected;
    private final List<ItemStack> mHiddenItems = new ArrayList<>();
    private final List<ItemStack> mItems = new ArrayList<>();
    private List<ItemStack> mSource;
    private final Inputs mInputs;
    private final BooleanSupplier mVictimKnockedDown;
    private final IntSupplier mRoll0to99;
    private final Listener mListener;

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:20-40 @ f4bec41.
    public PickpocketItemModel(List<ItemStack> source, Inputs inputs,
                               BooleanSupplier victimKnockedDown, boolean hideItems,
                               IntSupplier roll0to99, Listener listener) {
        float chance = inputs.thiefSneak();
        mInputs = inputs;
        mVictimKnockedDown = victimKnockedDown;
        mRoll0to99 = roll0to99;
        mListener = listener != null ? listener : NO_OP_LISTENER;
        // Caller's snapshot duty: upstream mSourceModel->update() (cpp:29)
        // has no Java counterpart; source is already the refreshed list.
        if (hideItems) {
            for (int i = 0; i < source.size(); ++i) {
                if (roll0to99.getAsInt() > chance) {
                    mHiddenItems.add(source.get(i));
                }
            }
        }
        update(source);
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:42-45 @ f4bec41.
    public boolean allowedToUseItems() {
        return false;
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:47-54 @ f4bec41.
    public ItemStack getItem(int index) {
        if (index < 0) {
            throw new IllegalArgumentException("Invalid index supplied");
        }
        if (mItems.size() <= index) {
            throw new IllegalArgumentException("Item index out of range");
        }
        return mItems.get(index);
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:56-59 @ f4bec41.
    public int getItemCount() {
        return mItems.size();
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.hpp:25-26 @ f4bec41.
    public boolean pickpocketDetected() {
        return mPickpocketDetected;
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.hpp:31-31 @ f4bec41.
    public List<ItemStack> visibleItems() {
        return List.copyOf(mItems);
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:61-77 @ f4bec41.
    public void update(List<ItemStack> source) {
        mSource = source;
        mItems.clear();
        for (ItemStack item : source) {
            // Bound items may not be stolen (cpp:69-71).
            if ((item.flags & ItemStack.FLAG_BOUND) != 0) {
                continue;
            }
            boolean hidden = mHiddenItems.stream().anyMatch(h -> ItemModel.stacksEqual(h, item));
            if (!hidden && item.type != ItemStack.Type.Equipped) {
                mItems.add(item);
            }
        }
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:79-83 @ f4bec41.
    public boolean onDropItem(ItemStack item, int count) {
        // Don't allow "reverse pickpocket" (cpp:81).
        return false;
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:85-102 @ f4bec41.
    public void onClose(boolean containerModeActive) {
        // Make sure we were actually closed, rather than just temporarily
        // hidden (cpp:87-91). DIFFERS: the boolean replaces the upstream
        // WindowManager.containsMode(GM_Container) read (cpp:88).
        if (containerModeActive || mPickpocketDetected) {
            return;
        }
        if (PickpocketRules.finish(mInputs.thiefAgility(), mInputs.thiefLuck(), mInputs.thiefSneak(),
                mInputs.thiefFatigueTerm(), mInputs.victimAgility(), mInputs.victimLuck(),
                mInputs.victimSneak(), mInputs.victimFatigueTerm(), mRoll0to99.getAsInt())) {
            mListener.onCommitCrimePickpocket();
            mPickpocketDetected = true;
            mListener.onCloseContainer();
        }
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:104-117 @ f4bec41.
    public boolean onTakeItem(ItemStack item, int count) {
        if (victimKnockedDown()) {
            // DIFFERS: upstream delegates to mSourceModel->onTakeItem
            // (cpp:107), whose base default returns true
            // (itemmodel.cpp:77-80 @ f4bec41); Java has no source model
            // and the actual move stays with the integrator.
            return true;
        }
        boolean success = stealItem(item, count);
        if (success) {
            mListener.onItemTaken(item, count);
        }
        return success;
    }

    // OpenMW apps/openmw/mwgui/pickpocketitemmodel.cpp:119-135 @ f4bec41.
    private boolean stealItem(ItemStack item, int count) {
        boolean detected = PickpocketRules.pick(itemValue(item), count,
            mInputs.thiefAgility(), mInputs.thiefLuck(), mInputs.thiefSneak(), mInputs.thiefFatigueTerm(),
            mInputs.victimAgility(), mInputs.victimLuck(), mInputs.victimSneak(), mInputs.victimFatigueTerm(),
            mRoll0to99.getAsInt());
        if (detected) {
            mListener.onCommitCrimePickpocket();
            mPickpocketDetected = true;
            mListener.onCloseContainer();
            return false;
        } else {
            mListener.onSkillUsageSucceeded();
        }
        return true;
    }

    private boolean victimKnockedDown() {
        // Live read per take (cpp:106); a null supplier reads as false.
        return mVictimKnockedDown != null && mVictimKnockedDown.getAsBoolean();
    }

    // OpenMW apps/openmw/mwmechanics/pickpocket.cpp:63-65 @ f4bec41 (getValue).
    private static int itemValue(ItemStack item) {
        return item.obj == null ? 0 : item.obj.value;
    }
}
