package io.github.jvmmw.save;

/**
 * Pure port of {@code QuickSaveManager}: visit the current
 * character's slots, count those whose description matches the
 * quicksave name exactly, track the oldest by {@code <=} timestamp
 * (a later visit wins a tie), then either create a new slot
 * (visited {@code <} max) or recycle the oldest visited slot.
 * Single-use per quicksave, as upstream constructs a fresh manager
 * per call ({@code statemanagerimp.cpp:383} @ f4bec41).
 */
public final class QuickSavePicker {
    /** Slot answers the picker needs (description + timestamp). */
    public interface SlotRef {
        String description();

        long timestampMillis();
    }

    private final String saveName;
    private final int maxSaves;
    private int slotsVisited;
    private SlotRef oldestSlotVisited;

    // OpenMW apps/openmw/mwstate/quicksavemanager.cpp:3-9 @ f4bec41.
    // Upstream maxSaves is unsigned; negative Java input is rejected.
    public QuickSavePicker(String saveName, int maxSaves) {
        if (maxSaves < 0) {
            throw new IllegalArgumentException("maxSaves must be >= 0: " + maxSaves);
        }
        this.saveName = saveName == null ? "" : saveName;
        this.maxSaves = maxSaves;
        this.slotsVisited = 0;
        this.oldestSlotVisited = null;
    }

    // OpenMW quicksavemanager.cpp:11-19 @ f4bec41: exact description
    // match (std::string ==) counts; matching slots race for oldest.
    public void visitSave(SlotRef saveSlot) {
        if (saveSlot != null && saveName.equals(saveSlot.description())) {
            ++slotsVisited;
            if (isOldestSave(saveSlot)) {
                oldestSlotVisited = saveSlot;
            }
        }
    }

    // OpenMW quicksavemanager.cpp:21-26 @ f4bec41: null oldest reads
    // true; otherwise compare <= (later visit wins an equal stamp).
    public boolean isOldestSave(SlotRef compare) {
        if (oldestSlotVisited == null) {
            return true;
        }
        if (compare == null) {
            return false;
        }
        return compare.timestampMillis() <= oldestSlotVisited.timestampMillis();
    }

    // OpenMW quicksavemanager.cpp:28-31 @ f4bec41.
    public boolean shouldCreateNewSlot() {
        return slotsVisited < maxSaves;
    }

    // OpenMW quicksavemanager.cpp:33-38 @ f4bec41: null means the
    // caller creates a new slot; otherwise recycle the returned slot.
    public SlotRef getNextQuickSaveSlot() {
        if (shouldCreateNewSlot()) {
            return null;
        }
        return oldestSlotVisited;
    }

    public String saveName() {
        return saveName;
    }

    public int maxSaves() {
        return maxSaves;
    }

    /** Matching slots visited so far (upstream mSlotsVisited). */
    public int slotsVisited() {
        return slotsVisited;
    }
}
