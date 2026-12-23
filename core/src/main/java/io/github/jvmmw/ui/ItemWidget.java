package io.github.jvmmw.ui;

import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.ItemModel.ItemStack;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One 42px inventory icon cell: frame art by state, item icon, count badge.
 * Ported from OpenMW {@code ItemWidget} (itemwidget.cpp:20-219,
 * itemwidget.hpp:24-30 @ f4bec41). The Java cell is a plain Group;
 * the C++ frame tile crop (44px of the 64px texture, :192-216) is
 * applied in setFrame, then stretched to the cell.
 */
public final class ItemWidget extends Group {
    /** ItemState (itemwidget.hpp:24-30 @ f4bec41), declaration order kept. */
    public enum ItemState {
        None,
        Equip,
        Barter,
        Magic
    }

    public static final float SIZE = 42f;

    private static final Map<String, TextureRegionDrawable> FRAME_CACHE = new HashMap<>();
    private static final Map<String, TextureRegionDrawable> ICON_CACHE = new HashMap<>();

    private final Image frame;
    private final Image icon;
    private final Label text;
    private String currentIcon = "";
    private String currentFrame = "";
    private boolean largeText;

    public ItemWidget(Skin skin) {
        setSize(SIZE, SIZE);
        frame = new Image();
        frame.setSize(SIZE, SIZE);
        frame.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
        icon = new Image();
        icon.setSize(SIZE, SIZE);
        icon.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
        text = new Label("", skin);
        text.setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
        addActor(frame);
        addActor(icon);
        addActor(text);
    }

    /** Large-text branch of getCountString (:26-40); the app's font size picks it. */
    public void setLargeText(boolean largeText) {
        this.largeText = largeText;
    }

    // OpenMW itemwidget.cpp:20-50 @ f4bec41 (anon getCountString).
    public static String countString(int count, boolean largeText) {
        if (count == 1) {
            return "";
        }
        // With small text size we can use up to 4 characters, while with large ones - only up to 3.
        if (largeText) {
            if (count > 999999999) {
                return (count / 1000000000) + "b";
            } else if (count > 99999999) {
                return ">9m";
            } else if (count > 999999) {
                return (count / 1000000) + "m";
            } else if (count > 99999) {
                return ">9k";
            } else if (count > 999) {
                return (count / 1000) + "k";
            } else {
                return Integer.toString(count);
            }
        }
        if (count > 999999999) {
            return (count / 1000000000) + "b";
        } else if (count > 999999) {
            return (count / 1000000) + "m";
        } else if (count > 9999) {
            return (count / 1000) + "k";
        } else {
            return Integer.toString(count);
        }
    }

    // OpenMW itemwidget.cpp:174-190 @ f4bec41 (background texture choice in setItem).
    public static String framePath(boolean isMagic, ItemState state) {
        String backgroundTex = "textures\\menu_icon";
        if (isMagic) {
            backgroundTex += "_magic";
        }
        if (state == ItemState.None) {
            if (!isMagic) {
                backgroundTex = "";
            }
        } else if (state == ItemState.Equip) {
            backgroundTex += "_equip";
        } else if (state == ItemState.Barter) {
            backgroundTex += "_barter";
        }
        if (!backgroundTex.isEmpty()) {
            backgroundTex += ".dds";
        }
        return backgroundTex;
    }

    // OpenMW itemwidget.cpp:102-107 @ f4bec41 (setCount).
    public void setCount(int count) {
        text.setText(countString(count, largeText));
        layoutBadge();
    }

    // OpenMW itemwidget.cpp:109-120 @ f4bec41 (setIcon by path).
    public void setIcon(String iconPath) {
        String path = iconPath == null ? "" : iconPath;
        if (currentIcon.equals(path)) {
            return;
        }
        currentIcon = path;
        icon.setDrawable(path.isEmpty() ? null : resolve(path, true));
        // Image.setDrawable resizes the actor to the drawable's own size
        // (256px weapon icons), so pin the cell size back afterwards.
        icon.setSize(SIZE, SIZE);
    }

    public void setFrame(String frameTexture) {
        setFrame(frameTexture, false);
    }

    // OpenMW itemwidget.cpp:122-135,:192-216 @ f4bec41: the frame is
    // the 44px crop of the (64px) texture at scale texH/64, offset by
    // 2px for barter; drawing the whole texture would shrink the
    // border art inside the cell.
    private void setFrame(String frameTexture, boolean barterInset) {
        String path = frameTexture == null ? "" : frameTexture;
        String key = barterInset ? path + "#barter" : path;
        if (currentFrame.equals(key)) {
            return;
        }
        currentFrame = key;
        com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable drawable =
            path.isEmpty() ? null : resolve(path, false);
        if (drawable != null) {
            TextureRegion src = drawable.getRegion();
            float scale = src.getRegionHeight() / 64f;
            int d = Math.max(1, Math.round(44f * scale));
            int off = barterInset ? Math.round(2f * scale) : 0;
            TextureRegion crop = new TextureRegion(src.getTexture(),
                src.getRegionX() + off, src.getRegionY() + off, d, d);
            drawable = new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(crop);
        }
        frame.setDrawable(drawable);
        frame.setSize(SIZE, SIZE);
    }

    // OpenMW itemwidget.cpp:137-152 @ f4bec41 (setIcon by pointer):
    // empty icon falls back to "default icon.tga", missing files too.
    // The BSA ships it as icons\default icon.dds; our resolver has no
    // .tga-to-.dds fallback, so the .dds name is used directly.
    public void setIcon(EsmObject obj) {
        String iconPath = obj == null || obj.icon == null ? "" : obj.icon;
        if (iconPath.isEmpty()) {
            iconPath = "default icon.dds";
        }
        String resolved = correctPath(iconPath);
        if (resolve(resolved, true) == null) {
            resolved = correctPath("default icon.dds");
        }
        setIcon(resolved);
    }

    // OpenMW itemwidget.cpp:154-219 @ f4bec41 (setItem); the mScales texture
    // sizing (:192-216) is dropped with the tile crop above.
    public void setItem(EsmObject obj, ItemState state) {
        if (obj == null) {
            // Empty ptr branch (:159-170).
            setFrame("");
            icon.setDrawable(null);
            currentIcon = "";
            text.setText("");
            return;
        }
        boolean isMagic = obj.enchantId != null && !obj.enchantId.isEmpty();
        setFrame(framePath(isMagic, state), state == ItemState.Barter && !isMagic);
        setIcon(obj);
    }

    /** Stack form: Equip/Barter state from the stack type (itemview.cpp:126-132). */
    public void setItem(ItemStack stack) {
        if (stack == null) {
            setItem((EsmObject) null, ItemState.None);
            setCount(1);
            return;
        }
        ItemState state = ItemState.None;
        if (stack.type == ItemStack.Type.Barter) {
            state = ItemState.Barter;
        } else if (stack.type == ItemStack.Type.Equipped) {
            state = ItemState.Equip;
        }
        setItem(stack.obj, state);
        setCount(stack.count);
    }

    private void layoutBadge() {
        text.pack();
        text.setPosition(SIZE - text.getWidth() - 2f, 2f, Align.bottomLeft);
    }

    /**
     * correctIconPath analogue (itemwidget.cpp:137-152 @ f4bec41):
     * icons\ first, then the path as given. ESM ITEX values name .tga
     * files (e.g. w\tx_iron_longsword.tga) while the archive ships
     * icons\w\tx_iron_longsword.dds, so resolution also tries the
     * .dds spelling (OpenMW's VFS does the same fallback).
     */
    static String correctPath(String iconPath) {
        String normalized = iconPath.replace('\\', '/');
        String[] candidates = {"icons/" + normalized, normalized};
        for (String candidate : candidates) {
            if (resolve(candidate, true) != null) {
                return candidate;
            }
        }
        return candidates[0];
    }

    /** The .dds spelling of a .tga path, or null for other paths. */
    private static String ddsVariant(String path) {
        return path.endsWith(".tga") ? path.substring(0, path.length() - 4) + ".dds" : null;
    }

    private static TextureRegionDrawable resolve(String vfsPath, boolean iconCache) {
        String path = vfsPath.replace('\\', '/');
        Map<String, TextureRegionDrawable> cache = iconCache ? ICON_CACHE : FRAME_CACHE;
        TextureRegionDrawable cached = cache.get(path);
        if (cached != null) {
            return cached;
        }
        TextureRegionDrawable drawable = resolveDirect(path.toLowerCase(Locale.ROOT));
        if (drawable == null) {
            String variant = ddsVariant(path.toLowerCase(Locale.ROOT));
            if (variant != null) {
                drawable = resolveDirect(variant);
                if (drawable != null) {
                    cache.put(variant, drawable);
                }
            }
        }
        if (drawable != null) {
            cache.put(path, drawable);
        }
        return drawable;
    }

    private static TextureRegionDrawable resolveDirect(String lowerPath) {
        try {
            TextureRegion region = MenuTextures.region(lowerPath);
            return new TextureRegionDrawable(region);
        } catch (Exception e) {
            return null;
        }
    }
}
