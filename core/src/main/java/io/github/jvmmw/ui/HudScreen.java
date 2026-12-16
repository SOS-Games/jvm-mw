package io.github.jvmmw.ui;

import io.github.jvmmw.actor.ActorVitals;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.Align;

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
