package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

/**
 * The one recipe for building a tracked Morrowind window, so new
 * windows cannot repeat the layout traps the early windows hit:
 * tables center their content block by default (leftover space
 * shifts every child right/down), pack-sized windows overflow
 * small stages, and the double border (outer panel ring plus the
 * thin inner ring whose top edge forms the title strip) was
 * hand-built differently in each window.
 *
 * <p>A {@link Frame} is the outer window table with the panel
 * background, holding one body table at its top-left; the body
 * carries the thin inner border when one is supplied and holds
 * all content rows. Title plates stay separate actors positioned
 * by each window (their captions differ), following the pattern
 * in {@link InventoryWindow} and {@link CharacterScreen}.
 *
 * <p>Sizing comes in two shapes, both here: fraction-tracked
 * windows grow their {@link UiScale#fractionRect} to a minimum
 * design size via {@link #growToMin} (never crushed, never off
 * stage), and fixed-content windows {@link #pack} then fit to
 * the stage via {@link #packFit} and {@link #clampPosition}.
 */
public final class MwWindow {

    /** Outer window table, inner body table, and body's cell in it. */
    public record Frame(Table window, Table body, Cell<?> bodyCell) {
    }

    private MwWindow() {
    }

    /** A table aligned top-left, never the libGDX default center. */
    public static Table tl() {
        Table table = new Table();
        table.align(Align.topLeft);
        return table;
    }

    /** Skin-backed {@link #tl()}. */
    public static Table tl(Skin skin) {
        if (skin == null) {
            return tl();
        }
        Table table = new Table(skin);
        table.align(Align.topLeft);
        return table;
    }

    /**
     * Window frame: panel background on the window, thin inner
     * border on the body, body as the window's top-left cell.
     * Either drawable may be null (artless windows in tests).
     * Callers configure {@code bodyCell} (width/height/expand)
     * and add content rows to {@code body}.
     */
    public static Frame frame(Skin skin, Drawable background, Drawable thinBorder) {
        Table window = new Table(skin);
        window.setBackground(background);
        // The window table itself must not center its block either:
        // with a bare body cell the leftover width would push the
        // body right by half the slack (the original margin bug).
        window.align(Align.topLeft);
        Table body = tl(skin);
        if (thinBorder != null) {
            body.setBackground(thinBorder);
        }
        Cell<?> bodyCell = window.add(body).align(Align.topLeft);
        return new Frame(window, body, bodyCell);
    }

    /**
     * Grow a fraction rect ({@code {x, yBottom, w, h}} from
     * {@link UiScale#fractionRect}) to at least the minimum design
     * size, capped by the stage, then clamp the position back
     * on-stage. Mutates and returns the rect. This is the exact
     * sequence the tracked windows used by hand (ContainerWindow
     * onResize); below the minimum the window fills the stage
     * instead of crushing its rows.
     */
    public static float[] growToMin(float[] rect, float stageW, float stageH, float minW, float minH) {
        rect[2] = Math.min(stageW, Math.max(rect[2], minW));
        rect[3] = Math.min(stageH, Math.max(rect[3], minH));
        rect[0] = Math.max(0f, Math.min(rect[0], stageW - rect[2]));
        rect[1] = Math.max(0f, Math.min(rect[1], stageH - rect[3]));
        return rect;
    }

    /**
     * Pack a fixed-content window and shrink it to the stage if
     * its packed size exceeds it. Content wider/taller than the
     * stage still overflows its frame; this only guarantees the
     * window rect itself fits, so positioning can clamp it whole.
     */
    public static void packFit(Table window, float stageW, float stageH) {
        window.pack();
        float w = Math.min(window.getWidth(), Math.max(0f, stageW));
        float h = Math.min(window.getHeight(), Math.max(0f, stageH));
        if (w != window.getWidth() || h != window.getHeight()) {
            window.setSize(w, h);
        }
    }

    /** Clamp an actor's position so its rect stays inside the stage. */
    public static void clampPosition(Actor actor, float stageW, float stageH) {
        actor.setPosition(
            WindowChrome.clampX(actor.getX(), actor.getWidth(), stageW),
            WindowChrome.clampY(actor.getY(), actor.getHeight(), stageH));
    }
}
