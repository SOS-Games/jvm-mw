package io.github.jvmmw.ui;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.resource.TestData;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Align;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The always-on HUD (ui-framework slice 2): health, magicka, and fatigue
 * bars bottom-left plus a center crosshair. Data in through
 * {@link #applyValues}; the screen reaches into nothing else. Bars draw
 * from one generated white pixel, tinted per draw.
 */
public final class HudScreen extends UiScreen {
    private static final float BAR_W = 220f;
    private static final float BAR_H = 14f;
    private static final float BAR_GAP = 6f;
    private static final float MARGIN = 16f;

    private final Bar healthBar = new Bar(0.78f, 0.16f, 0.16f);
    private final Bar magickaBar = new Bar(0.16f, 0.24f, 0.82f);
    private final Bar fatigueBar = new Bar(0.2f, 0.66f, 0.24f);
    /** Last damaged enemy's health, bottom center (OpenMW-style). */
    private final Bar enemyBar = new Bar(0.78f, 0.16f, 0.16f);
    private final Actor crosshair;
    private final Texture whiteTex;
    private final TextureRegion white;
    /** Selected spell name and first-effect icon, bottom-right (classic Morrowind box). */
    private final Actor spellBox;
    private final BitmapFont spellFont;
    private final Map<String, TextureRegion> spellIcons = new HashMap<>();
    private String spellName = "";
    private String spellIconPath = "";
    private TextureRegion spellIcon;
    /** Overencumbered warning icon above the spell box (vanilla icons/weight.dds). */
    private final Actor encumbranceBox;
    private TextureRegion encumbranceIcon;
    private boolean encumbranceIconTried;
    private boolean overencumbered;

    public HudScreen() {
        super("hud", new Group());
        Group root = (Group) root();
        root.setTouchable(Touchable.disabled);
        Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        px.setColor(1f, 1f, 1f, 1f);
        px.fill();
        whiteTex = new Texture(px);
        px.dispose();
        white = new TextureRegion(whiteTex);
        for (Bar bar : new Bar[] {healthBar, magickaBar, fatigueBar}) {
            bar.setSize(BAR_W, BAR_H);
            bar.setTouchable(Touchable.disabled);
            root.addActor(bar);
        }
        crosshair = new Actor() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                float x = getX();
                float y = getY();
                float w = getWidth();
                float h = getHeight();
                float oldR = batch.getColor().r;
                float oldG = batch.getColor().g;
                float oldB = batch.getColor().b;
                float oldA = batch.getColor().a;
                batch.setColor(1f, 1f, 1f, 0.75f * parentAlpha);
                batch.draw(white, x, y + h * 0.5f - 1f, w, 2f);
                batch.draw(white, x + w * 0.5f - 1f, y, 2f, h);
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        crosshair.setSize(13f, 13f);
        crosshair.setTouchable(Touchable.disabled);
        root.addActor(crosshair);
        enemyBar.setSize(180f, 10f);
        enemyBar.setTouchable(Touchable.disabled);
        enemyBar.setVisible(false);
        root.addActor(enemyBar);
        spellFont = GameFonts.loadDefault();
        spellBox = new Actor() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                float x = getX();
                float y = getY();
                float w = getWidth();
                float h = getHeight();
                float oldR = batch.getColor().r;
                float oldG = batch.getColor().g;
                float oldB = batch.getColor().b;
                float oldA = batch.getColor().a;
                batch.setColor(0f, 0f, 0f, 0.45f * parentAlpha);
                batch.draw(white, x, y, w, h);
                float iconSize = 32f;
                float pad = 4f;
                if (spellIcon != null) {
                    batch.setColor(1f, 1f, 1f, parentAlpha);
                    batch.draw(spellIcon, x + pad, y + (h - iconSize) * 0.5f, iconSize, iconSize);
                }
                float textX = x + pad + iconSize + 6f;
                float textY = y + h * 0.5f + spellFont.getCapHeight() * 0.5f;
                spellFont.setColor(0f, 0f, 0f, parentAlpha);
                spellFont.draw(batch, spellName, textX + 1f, textY - 1f);
                spellFont.setColor(1f, 1f, 1f, parentAlpha);
                spellFont.draw(batch, spellName, textX, textY);
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        spellBox.setSize(180f, 40f);
        spellBox.setTouchable(Touchable.disabled);
        spellBox.setVisible(false);
        root.addActor(spellBox);
        encumbranceBox = new Actor() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                float x = getX();
                float y = getY();
                float w = getWidth();
                float h = getHeight();
                float oldR = batch.getColor().r;
                float oldG = batch.getColor().g;
                float oldB = batch.getColor().b;
                float oldA = batch.getColor().a;
                batch.setColor(0f, 0f, 0f, 0.45f * parentAlpha);
                batch.draw(white, x, y, w, h);
                if (encumbranceIcon != null) {
                    batch.setColor(1f, 1f, 1f, parentAlpha);
                    batch.draw(encumbranceIcon, x + (w - 32f) * 0.5f, y + (h - 32f) * 0.5f, 32f, 32f);
                } else {
                    spellFont.setColor(1f, 0.25f, 0.25f, parentAlpha);
                    spellFont.draw(batch, "!", x + w * 0.5f - 3f,
                        y + h * 0.5f + spellFont.getCapHeight() * 0.5f);
                }
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        encumbranceBox.setSize(40f, 40f);
        encumbranceBox.setTouchable(Touchable.disabled);
        encumbranceBox.setVisible(false);
        root.addActor(encumbranceBox);
    }

    /** Place bars bottom-left and the crosshair center for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        float y = MARGIN;
        fatigueBar.setPosition(MARGIN, y, Align.bottomLeft);
        y += BAR_H + BAR_GAP;
        magickaBar.setPosition(MARGIN, y, Align.bottomLeft);
        y += BAR_H + BAR_GAP;
        healthBar.setPosition(MARGIN, y, Align.bottomLeft);
        crosshair.setPosition(stageWidth * 0.5f - crosshair.getWidth() * 0.5f,
            stageHeight * 0.5f - crosshair.getHeight() * 0.5f, Align.bottomLeft);
        enemyBar.setPosition(stageWidth * 0.5f - enemyBar.getWidth() * 0.5f,
            MARGIN, Align.bottomLeft);
        spellBox.setPosition(stageWidth - MARGIN - spellBox.getWidth(), MARGIN, Align.bottomLeft);
        encumbranceBox.setPosition(stageWidth - MARGIN - encumbranceBox.getWidth(),
            MARGIN + spellBox.getHeight() + 8f, Align.bottomLeft);
    }

    /**
     * Show the weight icon while the player is over the carry limit.
     * Repeat calls with the same value are no-ops.
     */
    public void setOverencumbered(boolean over) {
        if (over == overencumbered) {
            return;
        }
        overencumbered = over;
        if (over && !encumbranceIconTried) {
            encumbranceIconTried = true;
            String[] candidates = {
                "icons/weight.dds", "textures/icons/weight.dds", "textures/icons/b_weight.dds"
            };
            for (String path : candidates) {
                if (!TestData.vfsExists(path)) {
                    continue;
                }
                TextureRegion region = spellIcons.get(path);
                if (region == null) {
                    try {
                        region = MenuTextures.region(path);
                        spellIcons.put(path, region);
                    } catch (Exception e) {
                        region = null;
                    }
                }
                encumbranceIcon = region;
                if (region != null) {
                    break;
                }
            }
        }
        encumbranceBox.setVisible(over);
    }

    /**
     * Show the selected spell by name with its first effect's icon.
     * Repeat calls with the same values are no-ops, so the app can push
     * the selection every frame.
     */
    public void setSelectedSpell(String name, String icon) {
        String n = name == null ? "" : name;
        String i = icon == null ? "" : icon;
        if (n.equals(spellName) && i.equals(spellIconPath)) {
            return;
        }
        spellName = n;
        spellIconPath = i;
        spellIcon = null;
        if (!i.isEmpty()) {
            String path = resolveIconPath(i);
            if (path != null) {
                TextureRegion region = spellIcons.get(path);
                if (region == null) {
                    try {
                        region = MenuTextures.region(path);
                        spellIcons.put(path, region);
                    } catch (Exception e) {
                        region = null;
                    }
                }
                spellIcon = region;
            }
        }
        spellBox.setVisible(!n.isEmpty());
    }

    /** Big icon first (b_ prefix), then the plain icon, under icons/ then textures/. */
    private static String resolveIconPath(String icon) {
        String rel = icon.replace('\\', '/').toLowerCase(Locale.ROOT);
        int slash = rel.lastIndexOf('/');
        String dir = slash >= 0 ? rel.substring(0, slash + 1) : "";
        String file = slash >= 0 ? rel.substring(slash + 1) : rel;
        int dot = file.lastIndexOf('.');
        String stem = dot >= 0 ? file.substring(0, dot) : file;
        String[] candidates = {
            "textures/icons/" + dir + "b_" + stem + ".dds",
            "textures/icons/" + dir + stem + ".dds",
            "textures/" + dir + "b_" + stem + ".dds",
            "textures/" + dir + stem + ".dds"
        };
        for (String candidate : candidates) {
            if (TestData.vfsExists(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** Show the enemy bar at this health fraction and fade strength. */
    public void showEnemy(float fraction, float alpha) {
        enemyBar.setFraction(fraction);
        enemyBar.setAlpha(alpha);
        enemyBar.setVisible(true);
    }

    /** Hide the enemy bar. */
    public void hideEnemy() {
        enemyBar.setVisible(false);
    }

    /** Push fresh pool values in. No allocation. */
    public void applyValues(float health, float maxHealth, float magicka, float maxMagicka,
        float fatigue, float maxFatigue) {
        healthBar.setFraction(maxHealth > 0f ? health / maxHealth : 0f);
        magickaBar.setFraction(maxMagicka > 0f ? magicka / maxMagicka : 0f);
        fatigueBar.setFraction(maxFatigue > 0f ? fatigue / maxFatigue : 0f);
    }

    public void applyValues(ActorVitals vitals) {
        if (vitals != null) {
            applyValues(vitals.health, vitals.baseHealth, vitals.magicka, vitals.baseMagicka,
                vitals.fatigue, vitals.baseFatigue);
        }
    }

    public void dispose() {
        whiteTex.dispose();
        spellFont.dispose();
        for (TextureRegion region : spellIcons.values()) {
            region.getTexture().dispose();
        }
        spellIcons.clear();
    }

    /** One filled bar: dark track, colored fill to the current fraction. */
    private final class Bar extends Actor {
        private final float r;
        private final float g;
        private final float b;
        private float fraction = 1f;
        private float alpha = 1f;

        Bar(float r, float g, float b) {
            this.r = r;
            this.g = g;
            this.b = b;
        }

        void setFraction(float value) {
            fraction = Math.max(0f, Math.min(1f, value));
        }

        void setAlpha(float value) {
            alpha = Math.max(0f, Math.min(1f, value));
        }

        float fraction() {
            return fraction;
        }

        @Override
        public void draw(Batch batch, float parentAlpha) {
            float x = getX();
            float y = getY();
            float w = getWidth();
            float h = getHeight();
            float oldR = batch.getColor().r;
            float oldG = batch.getColor().g;
            float oldB = batch.getColor().b;
            float oldA = batch.getColor().a;
            batch.setColor(0f, 0f, 0f, 0.45f * parentAlpha * alpha);
            batch.draw(white, x, y, w, h);
            batch.setColor(r, g, b, parentAlpha * alpha);
            batch.draw(white, x, y, w * fraction, h);
            batch.setColor(oldR, oldG, oldB, oldA);
        }
    }
}
