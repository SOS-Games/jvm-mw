package io.github.jvmmw.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ProgressBar;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import io.github.jvmmw.esm.TextEncoding;
import io.github.jvmmw.resource.TestData;

import java.util.function.IntSupplier;

/**
 * Morrowind-side skin assembly, extracted from JvmMwApp: loads
 * the retained fonts, builds the default BitmapFont, loads the
 * menu texture pieces, and fills one libGDX Skin with the
 * Morrowind styles every screen looks up by name. Font names,
 * stems, encoding, and colors stay game data here; only the
 * shared DDS decode lives in the engine.
 */
public final class MwSkinFactory {

    /** Everything the assembly builds, handed back to the app. */
    public record Assembly(Skin skin, FontRegistry fonts, MwFontMeasurer measurer,
                           MenuTextures menuTextures, Drawable panel, BitmapFont font, Drawable dim) {
    }

    private MwSkinFactory() {
    }

    public static Assembly create(TextEncoding dataEncoding, IntSupplier guiFontSize) {
        FontRegistry fontRegistry = FontRegistry.forDataEncoding(dataEncoding);
        try {
            fontRegistry.loadFonts(TestData::readBytes, "magic_cards_regular", "daedric_font");
        } catch (RuntimeException e) {
            // A missing atlas keeps whatever loaded; skin falls back below.
        }
        MwFontMeasurer measurer = new MwFontMeasurer(fontRegistry, () -> guiFontSize.getAsInt(),
            path -> {
                try {
                    TestData.readBytes(path);
                    return true;
                } catch (Exception e) {
                    return false;
                }
            });
        BitmapFont font = GameFonts.loadDefault(fontRegistry, TestData::readBytes, guiFontSize.getAsInt());
        if (font == null) {
            font = GameFonts.loadDefault();
        }
        MenuTextures menuTextures = MenuTextures.load();
        Drawable panel = menuTextures != null ? menuTextures.panel()
            : borderedPanel(0.09f, 0.11f, 0.19f, 0.95f);

        Pixmap dimPm = new Pixmap(8, 8, Pixmap.Format.RGBA8888);
        dimPm.setColor(0.05f, 0.06f, 0.08f, 0.78f);
        dimPm.fill();
        Texture dimTex = new Texture(dimPm);
        dimPm.dispose();
        TextureRegionDrawable dim = new TextureRegionDrawable(dimTex);

        Skin skin = new Skin();
        skin.add("default", font);
        skin.add("DefaultFont", font);
        skin.add("Journalbook DefaultFont", font);
        BitmapFont scrollFont = GameFonts.loadNamed(fontRegistry, TestData::readBytes,
            "ScrollFont", guiFontSize.getAsInt());
        if (scrollFont != null) {
            skin.add("ScrollFont", scrollFont);
            skin.add("Journalbook ScrollFont", scrollFont);
        }
        Label.LabelStyle ls = new Label.LabelStyle(font, new Color(0.90f, 0.86f, 0.74f, 1f));
        skin.add("default", ls);
        Label.LabelStyle titleStyle = new Label.LabelStyle(font, new Color(0.85f, 0.70f, 0.40f, 1f));
        titleStyle.background = dim;
        skin.add("title", titleStyle);
        TextButton.TextButtonStyle tbs = new TextButton.TextButtonStyle();
        tbs.font = font;
        tbs.fontColor = new Color(0.90f, 0.82f, 0.62f, 1f);
        tbs.overFontColor = new Color(0.98f, 0.93f, 0.76f, 1f);
        tbs.downFontColor = new Color(0.90f, 0.82f, 0.62f, 1f);
        tbs.up = menuTextures != null ? menuTextures.buttonUp() : borderedPanel(0.16f, 0.20f, 0.34f, 1f);
        tbs.down = menuTextures != null ? menuTextures.buttonDown() : borderedPanel(0.10f, 0.13f, 0.24f, 1f);
        tbs.over = menuTextures != null ? menuTextures.buttonOver() : borderedPanel(0.23f, 0.28f, 0.44f, 1f);
        // Keyboard-focused buttons draw the hover art (KeyboardNavigation).
        tbs.focused = tbs.over;
        skin.add("default", tbs);
        Window.WindowStyle ws = new Window.WindowStyle(font, new Color(0.85f, 0.70f, 0.40f, 1f), panel);
        skin.add("default", ws);
        // CountDialog and the other text fields look this style up
        // by the name "default"; without it the app dies at startup.
        TextField.TextFieldStyle tfs = new TextField.TextFieldStyle();
        tfs.font = font;
        tfs.fontColor = new Color(0.90f, 0.86f, 0.74f, 1f);
        tfs.background = panel;
        tfs.cursor = dim;
        tfs.selection = dim;
        skin.add("default", tfs);
        Pixmap barPm = new Pixmap(8, 6, Pixmap.Format.RGBA8888);
        barPm.setColor(0.18f, 0.22f, 0.28f, 1f);
        barPm.fill();
        Texture barTex = new Texture(barPm);
        barPm.dispose();
        Pixmap knobPm = new Pixmap(10, 16, Pixmap.Format.RGBA8888);
        knobPm.setColor(0.72f, 0.62f, 0.42f, 1f);
        knobPm.fill();
        Texture knobTex = new Texture(knobPm);
        knobPm.dispose();
        Slider.SliderStyle sls = new Slider.SliderStyle();
        sls.background = new TextureRegionDrawable(barTex);
        sls.knob = new TextureRegionDrawable(knobTex);
        skin.add("default-horizontal", sls);
        Pixmap fillPm = new Pixmap(8, 6, Pixmap.Format.RGBA8888);
        fillPm.setColor(0.55f, 0.85f, 0.7f, 1f);
        fillPm.fill();
        Texture fillTex = new Texture(fillPm);
        fillPm.dispose();
        ProgressBar.ProgressBarStyle pbs = new ProgressBar.ProgressBarStyle();
        pbs.background = new TextureRegionDrawable(barTex);
        pbs.knobBefore = new TextureRegionDrawable(fillTex);
        skin.add("default-horizontal", pbs);
        ScrollPane.ScrollPaneStyle sps = new ScrollPane.ScrollPaneStyle();
        sps.vScroll = new TextureRegionDrawable(barTex).tint(new Color(0.20f, 0.24f, 0.36f, 0.9f));
        sps.vScrollKnob = new TextureRegionDrawable(barTex).tint(new Color(0.66f, 0.56f, 0.38f, 1f));
        if (menuTextures != null) {
            sps.vScroll = menuTextures.scrollTrack();
            sps.vScrollKnob = menuTextures.scrollKnob();
            // MW_ItemView-style framed pane with a horizontal bar
            // (the item grid scrolls sideways).
            // Pane border and horizontal bar are set per-pane by
            // ItemView (the global style stays vertical-only).
        }

        skin.add("default", sps);
        return new Assembly(skin, fontRegistry, measurer, menuTextures, panel, font, dim);
    }

    /**
     * Morrowind-style panel: dark blue fill, pale tan border with a darker
     * inner line. Drawn once on a 96px tile; the nine-patch insets keep the
     * border crisp at any size.
     */
    private static Drawable borderedPanel(float r, float g, float b, float a) {
        int s = 96;
        int border = 3;
        Pixmap pm = new Pixmap(s, s, Pixmap.Format.RGBA8888);
        pm.setColor(r, g, b, a);
        pm.fill();
        pm.setColor(0.68f, 0.58f, 0.40f, 1f);
        pm.fillRectangle(0, 0, s, border);
        pm.fillRectangle(0, s - border, s, border);
        pm.fillRectangle(0, 0, border, s);
        pm.fillRectangle(s - border, 0, border, s);
        pm.setColor(0.30f, 0.27f, 0.18f, 1f);
        pm.fillRectangle(border, border, s - 2 * border, 1);
        pm.fillRectangle(border, s - border - 1, s - 2 * border, 1);
        pm.fillRectangle(border, border, 1, s - 2 * border);
        pm.fillRectangle(s - border - 1, border, 1, s - 2 * border);
        Texture tex = new Texture(pm);
        pm.dispose();
        return new NinePatchDrawable(new NinePatch(tex, border + 1, border + 1, border + 1, border + 1));
    }
}
