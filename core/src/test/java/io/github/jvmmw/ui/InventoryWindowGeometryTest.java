package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: Table layout sets actor bounds without calling setSize
 * (libGDX Actor.setBounds fires sizeChanged instead), so ItemView's old
 * setSize override never ran in game: its scroll area stayed at the
 * first-laid-out 150x150 and the icon grid never reflowed on resize.
 */
class InventoryWindowGeometryTest {
    private static ItemModel.ItemStack stack(String id) {
        EsmObject obj = new EsmObject();
        obj.id = id;
        obj.rec = "WEAP";
        obj.name = id;
        return new ItemModel.ItemStack(obj, null, 1, false);
    }

    private static Actor scrollViewOf(ItemView view) throws Exception {
        Field f = ItemView.class.getDeclaredField("scrollView");
        f.setAccessible(true);
        return (Actor) f.get(view);
    }

    private static void validateAll(InventoryWindow w) {
        for (Table t : UiTestSupport.findAll(w.root(), Table.class)) {
            t.validate();
        }
    }

    @Test
    void itemGridScrollAreaFollowsPaneSizeOnResize() throws Exception {
        Skin skin = UiTestSupport.testSkin();
        InventoryWindow w = new InventoryWindow(skin, null, null, null);
        List<ItemModel.ItemStack> stacks = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            stacks.add(stack("item" + i));
        }
        w.updatePlayer(stacks, List.of(), 10, 100, 21);
        UiTestSupport.layout(w); // onResize(1280, 720)
        validateAll(w);

        ItemView view = w.getItemView();
        Actor scroll = scrollViewOf(view);
        assertTrue(view.getWidth() > 400f, "itemView width " + view.getWidth());
        assertEquals(view.getWidth(), scroll.getWidth(), 0.5f);
        assertEquals(view.getHeight(), scroll.getHeight(), 0.5f);
        List<ItemWidget> cells = UiTestSupport.findAll(w.root(), ItemWidget.class);
        assertEquals(12, cells.size());
        // First cell sits at the canvas top: y = viewHeight - 42.
        assertEquals(view.getHeight() - 42f, cells.get(0).getY(), 0.5f);

        // Avatar preview: repeated setAvatarPreview calls (one per frame
        // in game) must not shrink the image; the table cell fill owns
        // its size. Parking the actor at 1x1 stopped later layouts from
        // stretching it, leaving the avatar box blank.
        com.badlogic.gdx.graphics.Texture previewTex = new com.badlogic.gdx.graphics.Texture(
            new com.badlogic.gdx.graphics.Pixmap(220, 400, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888));
        com.badlogic.gdx.graphics.g2d.TextureRegion previewRegion =
            new com.badlogic.gdx.graphics.g2d.TextureRegion(previewTex);
        try {
            w.setAvatarPreview(previewRegion);
            validateAll(w);
            w.setAvatarPreview(previewRegion);
            validateAll(w);
            Field f = InventoryWindow.class.getDeclaredField("avatarPreview");
            f.setAccessible(true);
            Actor avatar = (Actor) f.get(w);
            assertTrue(avatar.getWidth() > 50f, "avatar preview width " + avatar.getWidth());
            assertTrue(avatar.getHeight() > 50f, "avatar preview height " + avatar.getHeight());
        } finally {
            previewTex.dispose();
        }

        // Grow the stage: the grid must reflow to the taller pane
        // (290px pane -> 6 rows, so cell 6 starts the second column).
        w.onResize(1536f, 864f);
        validateAll(w);
        assertEquals(view.getHeight(), scroll.getHeight(), 0.5f);
        assertEquals(view.getHeight() - 42f, cells.get(0).getY(), 0.5f);
        assertEquals(42f, cells.get(6).getX(), 0.5f);
        assertEquals(cells.get(0).getY(), cells.get(6).getY(), 0.5f);
    }
}
