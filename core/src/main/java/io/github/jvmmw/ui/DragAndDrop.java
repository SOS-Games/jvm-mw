package io.github.jvmmw.ui;

import io.github.jvmmw.esm.ItemModel.ItemStack;
import io.github.jvmmw.esm.ItemSortFilter;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

/**
 * Ghost-widget drag controller, ported from OpenMW {@code DragAndDrop}
 * (draganddrop.cpp:19-168, draganddrop.hpp @ f4bec41). Model objects
 * are opaque tokens here: the C++ moves items between live ItemModels
 * (:44, :117), Java reports the drop through {@link Listener} and the
 * integrator (stage-4) performs the transfer with the stage-1 rules.
 * The immediate-to-player move quirk (:38-63) stays integrator-side
 * for the same reason. Sounds go through {@link SoundHook}.
 */
public final class DragAndDrop {
    public interface Listener {
        /** Bound item dropped on a foreign model: #{sBarterDialog12} (:109). */
        void onBoundRefused(ItemStack item);

        /** Foreign-target drop accepted: perform the transfer here. */
        void onDropped(Object targetModel, ItemStack item, int count);

        /** Drag ended (drop on source, finish, or count hit zero). */
        void onFinished();
    }

    /** Up/down item sounds (:65-69, :100-104); null hook stays silent. */
    public interface SoundHook {
        void playUp(ItemStack item);
        void playDown(ItemStack item);
    }

    private boolean onDragAndDrop;
    private ItemWidget draggedWidget;
    private Object sourceModel;
    private ItemView sourceView;
    private ItemSortFilter sourceSortModel;
    private ItemStack item;
    private int draggedCount;
    private Listener listener;
    private SoundHook soundHook;

    // OpenMW draganddrop.cpp:19-27 @ f4bec41 (DragAndDrop ctor).
    public DragAndDrop() {
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void setSoundHook(SoundHook soundHook) {
        this.soundHook = soundHook;
    }

    /** mIsOnDragAndDrop (draganddrop.hpp:23). */
    public boolean isOnDragAndDrop() {
        return onDragAndDrop;
    }

    public ItemStack draggedItem() {
        return item;
    }

    public int draggedCount() {
        return draggedCount;
    }

    public Object sourceModel() {
        return sourceModel;
    }

    // OpenMW draganddrop.cpp:29-96 @ f4bec41 (startDrag), minus the
    // immediate-to-player quirk (:38-63, integrator-side) and the live
    // model move. The ghost widget (:77-88) follows via moveGhost.
    public void startDrag(ItemStack stack, int count, Object sourceModel, ItemView sourceView,
                          ItemSortFilter sortModel, Group topLayer, Skin skin) {
        startDrag(stack, count, sourceModel, sourceView, sortModel, topLayer, skin, true);
    }

    public void startDrag(ItemStack stack, int count, Object sourceModel, ItemView sourceView,
                          ItemSortFilter sortModel, Group topLayer, Skin skin, boolean playSound) {
        item = stack == null ? new ItemStack() : new ItemStack(stack);
        draggedCount = count;
        this.sourceModel = sourceModel;
        this.sourceView = sourceView;
        sourceSortModel = sortModel;

        if (playSound && soundHook != null && stack != null) {
            soundHook.playUp(stack);
        }
        if (sourceSortModel != null) {
            sourceSortModel.clearDragItems();
            sourceSortModel.addDragItem(item, count);
        }

        draggedWidget = new ItemWidget(skin);
        draggedWidget.setItem(item);
        draggedWidget.setCount(count);
        draggedWidget.setTouchable(Touchable.disabled);
        if (topLayer != null) {
            topLayer.addActor(draggedWidget);
        }

        onDragAndDrop = true;
        MwCursors.set("drop_ground");
        if (sourceView != null) {
            sourceView.update();
        }
    }

    /** ControllerFollowMouse analogue (:80-84): center the ghost on the pointer. */
    public void moveGhost(float x, float y) {
        if (draggedWidget != null) {
            draggedWidget.setPosition(x - draggedWidget.getWidth() * 0.5f,
                y - draggedWidget.getHeight() * 0.5f);
        }
    }

    // OpenMW draganddrop.cpp:98-130 @ f4bec41 (drop). Returns false when
    // the Bound refusal fires and the drag stays alive (:107-111).
    public boolean drop(Object targetModel, boolean playSound) {
        if (!onDragAndDrop) {
            return false;
        }
        if (playSound && soundHook != null && item != null) {
            soundHook.playDown(item);
        }
        // We can't drop a conjured item to the ground; the target container
        // should always be the source container (:106-111).
        if (item != null && item.isBound() && targetModel != sourceModel) {
            if (listener != null) {
                listener.onBoundRefused(item);
            }
            return false;
        }
        // If item is dropped where it was taken from, we don't need to do
        // anything - otherwise, do the transfer (:113-118).
        if (targetModel != sourceModel && listener != null) {
            listener.onDropped(targetModel, item, draggedCount);
        }
        finish();
        return true;
    }

    // OpenMW draganddrop.cpp:132-146 @ f4bec41 (update): the live stack
    // shrank under the drag, so the dragged count clamps to it.
    // availableCount is the C++ getAbsCount() of the dragged unit.
    public void update(int availableCount) {
        if (!onDragAndDrop) {
            return;
        }
        if (availableCount >= draggedCount) {
            return;
        }
        if (item != null) {
            item.count = availableCount;
        }
        draggedCount = availableCount;
        if (draggedWidget != null) {
            draggedWidget.setCount(draggedCount);
        }
        if (sourceSortModel != null) {
            sourceSortModel.clearDragItems();
            sourceSortModel.addDragItem(item, draggedCount);
        }
    }

    // OpenMW draganddrop.cpp:148-152 @ f4bec41 (onFrame): finish at zero.
    // liveCount is the C++ getCount() of the dragged unit.
    public void onFrame(int liveCount) {
        if (onDragAndDrop && liveCount == 0) {
            finish();
        }
    }

    // OpenMW draganddrop.cpp:154-168 @ f4bec41 (finish). The inventory
    // view refresh (:159) is the listener's job in Java.
    public void finish() {
        onDragAndDrop = false;
        MwCursors.set("arrow");
        if (sourceSortModel != null) {
            sourceSortModel.clearDragItems();
        }
        if (draggedWidget != null) {
            draggedWidget.remove();
            draggedWidget = null;
        }
        if (listener != null) {
            listener.onFinished();
        }
    }
}
