package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.jvmmw.actor.ActorVitals;
import io.github.jvmmw.resource.TestData;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
    /** HUD spell box click (hud.cpp:278 @ f4bec41 toggles the spell window). */
    private Runnable spellBoxClicked;

    public void setSpellBoxClicked(Runnable spellBoxClicked) {
        this.spellBoxClicked = spellBoxClicked;
    }
    private final BitmapFont spellFont;
    private final Map<String, TextureRegion> spellIcons = new HashMap<>();
    private String spellName = "";
    private String spellIconPath = "";
    private TextureRegion spellIcon;
    /** Equipped weapon name and icon, bottom-right left of the spell box (hud.cpp:281-291 @ f4bec41). */
    private final Actor weaponBox;
    private Runnable weaponBoxClicked;
    private TextureRegion weaponIcon;
    private String weaponName = "";
    private String weaponIconPath = "";

    public void setWeaponBoxClicked(Runnable weaponBoxClicked) {
        this.weaponBoxClicked = weaponBoxClicked;
    }
    /** Breath bar above the vitals stack, shown only underwater (actors.cpp:984-1023 @ f4bec41). */
    private final Bar breathBar = new Bar(0.35f, 0.6f, 1f);
    /** Active effect icons strip above the spell/encumbrance column (hud.cpp @ f4bec41). */
    private final Actor effectsStrip;
    private final List<String> effectIconPaths = new ArrayList<>();
    private final List<TextureRegion> effectRegions = new ArrayList<>();
    /** Cell/region name toast, top-left, 5 seconds (hud.cpp:281-291 @ f4bec41). */
    private final Label cellNameLabel;
    private float cellNameTimer;
    private float stageW;
    private float stageH;
    /** Overencumbered warning icon above the spell box (vanilla icons/weight.dds). */
    private final Actor encumbranceBox;
    private TextureRegion encumbranceIcon;
    private boolean encumbranceIconTried;
    private boolean overencumbered;
    /** Fullscreen werewolf vignette (textures\werewolfoverlay.dds @ f4bec41); player werewolf form only. */
    private final Actor werewolfOverlay;
    private TextureRegion werewolfOverlayRegion;
    private boolean werewolfOverlayTried;
    private boolean werewolfOverlayPushed;
    private boolean werewolfOverlayForm;
    private boolean werewolfOverlaySetting;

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
        werewolfOverlay = new Actor() {
            @Override
            public void draw(Batch batch, float parentAlpha) {
                if (werewolfOverlayRegion == null) {
                    return;
                }
                float oldR = batch.getColor().r;
                float oldG = batch.getColor().g;
                float oldB = batch.getColor().b;
                float oldA = batch.getColor().a;
                batch.setColor(1f, 1f, 1f, parentAlpha);
                batch.draw(werewolfOverlayRegion, getX(), getY(), getWidth(), getHeight());
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        werewolfOverlay.setTouchable(Touchable.disabled);
        werewolfOverlay.setVisible(false);
        root.addActor(werewolfOverlay);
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
        spellBox.setTouchable(Touchable.enabled);
        spellBox.setVisible(false);
        spellBox.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (spellBoxClicked != null) {
                    spellBoxClicked.run();
                }
            }
        });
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
        weaponBox = new Actor() {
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
                if (weaponIcon != null) {
                    batch.setColor(1f, 1f, 1f, parentAlpha);
                    batch.draw(weaponIcon, x + pad, y + (h - iconSize) * 0.5f, iconSize, iconSize);
                }
                float textX = x + pad + iconSize + 6f;
                float textY = y + h * 0.5f + spellFont.getCapHeight() * 0.5f;
                spellFont.setColor(0f, 0f, 0f, parentAlpha);
                spellFont.draw(batch, weaponName, textX + 1f, textY - 1f);
                spellFont.setColor(1f, 1f, 1f, parentAlpha);
                spellFont.draw(batch, weaponName, textX, textY);
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        weaponBox.setSize(160f, 40f);
        weaponBox.setTouchable(Touchable.enabled);
        weaponBox.setVisible(false);
        weaponBox.addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                if (weaponBoxClicked != null) {
                    weaponBoxClicked.run();
                }
            }
        });
        root.addActor(weaponBox);
        breathBar.setSize(BAR_W, BAR_H);
        breathBar.setTouchable(Touchable.disabled);
        breathBar.setVisible(false);
        root.addActor(breathBar);
        effectsStrip = new Actor() {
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
                batch.setColor(1f, 1f, 1f, parentAlpha);
                float ix = x + 4f;
                for (TextureRegion region : effectRegions) {
                    batch.draw(region, ix, y + (h - 24f) * 0.5f, 24f, 24f);
                    ix += 28f;
                }
                batch.setColor(oldR, oldG, oldB, oldA);
            }
        };
        effectsStrip.setSize(8f, 32f);
        effectsStrip.setTouchable(Touchable.disabled);
        effectsStrip.setVisible(false);
        root.addActor(effectsStrip);
        cellNameLabel = new Label("", new Label.LabelStyle(spellFont, Color.WHITE));
        cellNameLabel.setTouchable(Touchable.disabled);
        cellNameLabel.setVisible(false);
        root.addActor(cellNameLabel);
    }

    /** Place bars bottom-left and the crosshair center for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        stageW = stageWidth;
        stageH = stageHeight;
        werewolfOverlay.setBounds(0f, 0f, stageWidth, stageHeight);
        float y = MARGIN;
        fatigueBar.setPosition(MARGIN, y, Align.bottomLeft);
        y += BAR_H + BAR_GAP;
        magickaBar.setPosition(MARGIN, y, Align.bottomLeft);
        y += BAR_H + BAR_GAP;
        healthBar.setPosition(MARGIN, y, Align.bottomLeft);
        y += BAR_H + BAR_GAP;
        breathBar.setPosition(MARGIN, y, Align.bottomLeft);
        crosshair.setPosition(stageWidth * 0.5f - crosshair.getWidth() * 0.5f,
            stageHeight * 0.5f - crosshair.getHeight() * 0.5f, Align.bottomLeft);
        enemyBar.setPosition(stageWidth * 0.5f - enemyBar.getWidth() * 0.5f,
            MARGIN, Align.bottomLeft);
        spellBox.setPosition(stageWidth - MARGIN - spellBox.getWidth(), MARGIN, Align.bottomLeft);
        weaponBox.setPosition(stageWidth - MARGIN - spellBox.getWidth() - 8f - weaponBox.getWidth(),
            MARGIN, Align.bottomLeft);
        encumbranceBox.setPosition(stageWidth - MARGIN - encumbranceBox.getWidth(),
            MARGIN + spellBox.getHeight() + 8f, Align.bottomLeft);
        placeEffectsStrip();
        cellNameLabel.setPosition(MARGIN, stageHeight - MARGIN - cellNameLabel.getPrefHeight(),
            Align.bottomLeft);
    }

    private void placeEffectsStrip() {
        effectsStrip.setPosition(stageW - MARGIN - effectsStrip.getWidth(),
            MARGIN + spellBox.getHeight() + 8f + encumbranceBox.getHeight() + 8f, Align.bottomLeft);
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
     * Show the fullscreen werewolf overlay while the player is in
     * werewolf form (windowmanagerimp.cpp:2305-2312 @ f4bec41): only
     * with the GUI werewolf-overlay setting on and the texture
     * present; a missing texture draws nothing and never crashes.
     * Repeat calls with the same values are no-ops, so the app can
     * push the state every frame.
     */
    public void setWerewolfOverlay(boolean werewolfForm, boolean settingEnabled) {
        if (werewolfOverlayPushed && werewolfForm == werewolfOverlayForm
                && settingEnabled == werewolfOverlaySetting) {
            return;
        }
        werewolfOverlayPushed = true;
        werewolfOverlayForm = werewolfForm;
        werewolfOverlaySetting = settingEnabled;
        if (werewolfForm && settingEnabled && !werewolfOverlayTried) {
            werewolfOverlayTried = true;
            werewolfOverlayRegion = loadWerewolfOverlay();
        }
        werewolfOverlay.setVisible(werewolfOverlayVisible(werewolfForm, settingEnabled,
            werewolfOverlayRegion != null));
    }

    /** The werewolf overlay texture, loaded once through the icon cache; null when absent. */
    private TextureRegion loadWerewolfOverlay() {
        String path = "textures/werewolfoverlay.dds";
        if (!TestData.vfsExists(path)) {
            return null;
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
        return region;
    }

    /**
     * Upstream gate (windowmanagerimp.cpp:478-484,2305-2312 @ f4bec41):
     * player werewolf form, GUI setting on, and texture present are
     * all required; anything missing hides the overlay.
     */
    static boolean werewolfOverlayVisible(boolean werewolfForm, boolean settingEnabled,
        boolean textureAvailable) {
        return werewolfForm && settingEnabled && textureAvailable;
    }

    public boolean isWerewolfOverlayVisible() {
        return werewolfOverlay.isVisible();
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

    /**
     * Show the equipped weapon by name with its icon. Hidden when no
     * weapon is equipped. Repeat calls with the same values are no-ops.
     */
    public void setEquippedWeapon(String name, String icon) {
        String n = name == null ? "" : name;
        String i = icon == null ? "" : icon;
        if (n.equals(weaponName) && i.equals(weaponIconPath)) {
            return;
        }
        weaponName = n;
        weaponIconPath = i;
        weaponIcon = i.isEmpty() ? null : iconRegion(i);
        weaponBox.setVisible(!n.isEmpty());
    }

    /** Breath fraction (0..1) and underwater visibility for the breath bar. */
    public void setBreath(float fraction, boolean underwater) {
        breathBar.setFraction(fraction);
        breathBar.setVisible(underwater);
    }

    public float breathFraction() {
        return breathBar.fraction();
    }

    public boolean isBreathVisible() {
        return breathBar.isVisible();
    }

    public boolean isWeaponBoxVisible() {
        return weaponBox.isVisible();
    }

    /** Replace the active-effect icon strip. Repeat calls with the same paths are no-ops. */
    public void setActiveEffects(List<String> iconPaths) {
        List<String> incoming = iconPaths == null ? List.of() : iconPaths;
        if (incoming.equals(effectIconPaths)) {
            return;
        }
        effectIconPaths.clear();
        effectIconPaths.addAll(incoming);
        effectRegions.clear();
        for (String path : effectIconPaths) {
            TextureRegion region = path == null || path.isEmpty() ? null : iconRegion(path);
            if (region != null) {
                effectRegions.add(region);
            }
        }
        float w = effectRegions.isEmpty() ? 8f : 8f + effectRegions.size() * 28f - 4f;
        effectsStrip.setSize(w, 32f);
        effectsStrip.setVisible(!effectRegions.isEmpty());
        if (stageW > 0f) {
            placeEffectsStrip();
        }
    }

    public int activeEffectCount() {
        return effectRegions.size();
    }

    /** Show the cell or region name for five seconds (hud.cpp:281-291 @ f4bec41). */
    public void setCellName(String name) {
        String n = name == null ? "" : name;
        if (n.isEmpty()) {
            cellNameTimer = 0f;
            cellNameLabel.setVisible(false);
            cellNameLabel.setText("");
            return;
        }
        cellNameLabel.setText(n);
        cellNameLabel.setColor(1f, 1f, 1f, 1f);
        cellNameLabel.setVisible(true);
        cellNameTimer = 5f;
    }

    public boolean isCellNameVisible() {
        return cellNameLabel.isVisible();
    }

    /** Advance the cell-name toast timer; called once per frame by the app. */
    public void tickCellName(float delta) {
        if (cellNameTimer > 0f) {
            cellNameTimer -= delta;
            if (cellNameTimer <= 0f) {
                cellNameTimer = 0f;
                cellNameLabel.setVisible(false);
            } else {
                cellNameLabel.setColor(1f, 1f, 1f, Math.min(1f, cellNameTimer));
            }
        }
    }

    /** Cached icon region for an item or effect icon path, null when unresolvable. */
    private TextureRegion iconRegion(String icon) {
        String path = resolveIconPath(icon);
        if (path == null) {
            return null;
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
        return region;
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
