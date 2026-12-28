package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.ui.Cell;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.utils.Align;

import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Barter pane: merchant stock and your goods side by side, the buy
 * and sell piles under them, gold totals, an offer row for haggling
 * over the pile total, and Offer and Cancel. The app owns the stock,
 * goods, and piles; this screen only shows row labels and reports
 * clicks. Rows are pushed in on show (rebuild on show only, never
 * per frame).
 *
 * <p>Reflow: upstream {@code openmw_trade_window.layout:52} @ f4bec41
 * stretches one icon ItemView (window 600x360 :4, MinSize 428x245 :6).
 * This screen keeps the integrator's priced text rows
 * ({@code show(List<String>...)}, Listener by row index) for merchant
 * stock, your goods and both piles, so migrating onto the shared
 * ItemView ({@code ItemStack} icon model) is deferred: it would break
 * the show/Listener contract the app owns. Instead the four list
 * cells take explicit budgets derived from the window size (expandX
 * columns plus {@code relayoutLists}, the
 * {@code ContainerWindow.relayoutItemView} pattern), and border
 * resize follows the adopted-window pattern (capture resize listener
 * plus guard, {@code MwCursors} hover, {@code applyResize} clamped
 * [design pack, stage], {@code onResize} re-applies unless maximized).
 * Barter holds no DragAndDrop, so item-drag suppression defaults to
 * {@code () -> false} behind the usual setter seam.
 */
public final class BarterScreen extends UiScreen {
    public interface Listener {
        /** Merchant stock row clicked: add 1 to the buy pile. */
        void onBuyRow(int index);
        /** Your goods row clicked: add 1 to the sell pile. */
        void onSellRow(int index);
        /** Pile row clicked: remove 1 (buying=true is the buy pile). */
        void onPileRow(boolean buying, int index);
        /** The Offer button was clicked. */
        void onOffer();
        /**
         * The Haggle button was clicked with this signed player
         * offer (negative: the player is buying). The default
         * keeps the list-price Offer path for listeners that do
         * not haggle yet.
         */
        default void onHaggleOffer(int signedOffer) {
            onOffer();
        }
        /** The Cancel button was clicked: pop this screen off the stack. */
        void onCancel();
        /** This screen left the stack, by button or Esc. */
        void onPaneClosed();
    }

    private static final float COLUMN_WIDTH = 270f;
    private static final float LIST_HEIGHT = 190f;
    private static final float PILE_HEIGHT = 75f;

    private final Table window;
    private final Table body;
    private Cell stockCell;
    private Cell yoursCell;
    private Cell buyPileCell;
    private Cell sellPileCell;
    private float lastStageW;
    private float lastStageH;
    private final Table stock;
    private final Table yours;
    private final Table buyPile;
    private final Table sellPile;
    private final TitlePlate titlePlate;
    private final float inT;
    private final Label yourGold;
    private final Label merchantGold;
    private final Label balance;
    private final Label status;
    private final TextField offerField;
    private int haggleMerchantOffer;
    private int haggleSignedOffer;
    private int hagglePlayerGold;
    private int haggleMerchantGold;
    private boolean haggleContextSet;
    private Listener listener;
    // Border-resize adoption (WindowChrome.resizeListener), mirroring
    // ContainerWindow/SpellListScreen: hover maps zones via
    // MwCursors.cursorForZone, drag proposals apply through
    // applyResize. Suppressed while an item drag is active
    // (drop_ground precedence, DragAndDrop.java:109): this screen
    // holds no DragAndDrop, so the default supplier is () -> false
    // and the setter below is the integrator/test seam.
    private BooleanSupplier itemDragActive = () -> false;
    // User-resized size (0 = design pack). onResize re-applies it
    // after packFit, clamped [design pack, stage], unless the
    // maximized rect wins.
    private float userW;
    private float userH;
    // Last resize pointer name applied by hover, or null.
    private String hoverCursor;
    // Design pack captured at construction (the resize floor):
    // the packed size of the COLUMN_WIDTH lists plus fixed rows.
    // Upstream MinSize 428x245 (openmw_trade_window.layout:6 @
    // f4bec41) belongs to the single-grid layout; this four-list
    // layout packs taller/wider, so its own design pack floors.
    private float designW;
    private float designH;
    // Retained so border resizes persist through the same store the
    // move drag uses (bound in setSettingsStore).
    private WindowRectStore rectStore;

    /** Place the window's bottom-left corner (preview mode). */
    public void placeWindow(float x, float y) {
        window.setPosition(x, y);
    }

    public BarterScreen(Skin skin, Drawable background, Drawable divider) {
        this(skin, background, null, divider);
    }

    /** Frame ctor: thinBorder is the inner ring (MenuTextures.thinPanel()). */
    public BarterScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider) {
        this(skin, background, thinBorder, divider, null);
    }

    /** Frame + caption-plate ctor (plate art: MenuTextures.titlePlate()). */
    public BarterScreen(Skin skin, Drawable background, Drawable thinBorder, Drawable divider,
            Drawable titlePlateBackground) {
        super("barter", new Group());
        inT = background == null ? 0f : background.getTopHeight();
        UiWindow.Frame frame = UiWindow.frame(skin, background, thinBorder, titlePlateBackground);
        window = frame.window();
        body = frame.body();
        // Body fills the window when the pack floor makes the
        // window bigger than the content pref (a border-grown
        // frame needs the slack width and height).
        frame.bodyCell().expand().fill();
        titlePlate = new TitlePlate(skin, titlePlateBackground);
        UiWindow.captionCells(frame.caption(), frame.captionCell(), titlePlate, null);
        stock = new Table(skin);
        yours = new Table(skin);
        buyPile = new Table(skin);
        sellPile = new Table(skin);
        yourGold = new Label("", skin);
        merchantGold = new Label("", skin);
        balance = new Label("", skin);
        status = new Label("", skin);
        offerField = new TextField("0", skin);
        offerField.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                syncOfferFromField();
            }
        });

        ScrollPane stockList = new ScrollPane(stock, skin);
        stockList.setFadeScrollBars(false);
        stockList.setScrollingDisabled(true, false);
        hoverScrollFocus(stockList);
        ScrollPane yourList = new ScrollPane(yours, skin);
        yourList.setFadeScrollBars(false);
        yourList.setScrollingDisabled(true, false);
        hoverScrollFocus(yourList);
        ScrollPane buyPileList = new ScrollPane(buyPile, skin);
        buyPileList.setFadeScrollBars(false);
        buyPileList.setScrollingDisabled(true, false);
        hoverScrollFocus(buyPileList);
        ScrollPane sellPileList = new ScrollPane(sellPile, skin);
        sellPileList.setFadeScrollBars(false);
        sellPileList.setScrollingDisabled(true, false);
        hoverScrollFocus(sellPileList);

        Table leftColumn = new Table(skin);
        leftColumn.add(new Label("Merchant", skin)).align(Align.left).expandX().padBottom(4f).row();
        // Lists keep their design height but shrink (scroll) when
        // the stage clamps the window, instead of pushing the
        // Offer/Cancel row over the bottom border.
        stockCell = leftColumn.add(stockList).width(COLUMN_WIDTH).height(LIST_HEIGHT)
            .expandX().fillX().expandY().minHeight(56f);

        Table rightColumn = new Table(skin);
        rightColumn.add(new Label("Yours", skin)).align(Align.left).expandX().padBottom(4f).row();
        yoursCell = rightColumn.add(yourList).width(COLUMN_WIDTH).height(LIST_HEIGHT)
            .expandX().fillX().expandY().minHeight(56f);

        Table columns = new Table(skin);
        columns.add(leftColumn).expandX().expandY().fillX().fillY();
        columns.add(rightColumn).padLeft(12f).expandX().expandY().fillX().fillY();

        Table buyColumn = new Table(skin);
        buyColumn.add(new Label("Buying:", skin)).align(Align.left).expandX().padBottom(4f).row();
        buyPileCell = buyColumn.add(buyPileList).width(COLUMN_WIDTH).height(PILE_HEIGHT)
            .expandX().fillX().expandY().minHeight(28f);

        Table sellColumn = new Table(skin);
        sellColumn.add(new Label("Selling:", skin)).align(Align.left).expandX().padBottom(4f).row();
        sellPileCell = sellColumn.add(sellPileList).width(COLUMN_WIDTH).height(PILE_HEIGHT)
            .expandX().fillX().expandY().minHeight(28f);

        Table piles = new Table(skin);
        piles.add(buyColumn).expandX().expandY().fillX().fillY();
        piles.add(sellColumn).padLeft(12f).expandX().expandY().fillX().fillY();

        Table gold = new Table(skin);
        gold.add(yourGold).align(Align.left).expandX();
        gold.add(merchantGold).align(Align.right);

        TextButton offer = new TextButton("Offer", skin);
        offer.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onOffer();
                }
            }
        });
        TextButton cancel = new TextButton("Cancel", skin);
        cancel.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (listener != null) {
                    listener.onCancel();
                }
            }
        });

        TextButton decrease = new TextButton("-", skin);
        decrease.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                stepHaggleOffer(false);
            }
        });
        TextButton increase = new TextButton("+", skin);
        increase.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                stepHaggleOffer(true);
            }
        });
        TextButton haggle = new TextButton("Haggle", skin);
        haggle.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                syncOfferFromField();
                if (listener != null) {
                    listener.onHaggleOffer(haggleSignedOffer);
                }
            }
        });

        Table haggleRow = new Table(skin);
        haggleRow.add(new Label("Offer:", skin)).padRight(4f);
        haggleRow.add(offerField).width(70f).padRight(4f);
        haggleRow.add(decrease).padRight(4f);
        haggleRow.add(increase).padRight(8f);
        haggleRow.add(haggle);

        Table buttons = new Table();
        buttons.add(offer).padRight(6f);
        buttons.add(cancel);

        if (divider != null) {
            body.add(new Divider(divider)).fillX().padBottom(6f).row();
        }
        body.add(columns).expandX().fillX().expandY().fillY().padBottom(8f).row();
        body.add(piles).expandX().fillX().expandY().fillY().padBottom(8f).row();
        body.add(gold).fillX().padBottom(2f).row();
        body.add(balance).align(Align.center).padBottom(2f).row();
        body.add(status).align(Align.center).padBottom(6f).row();
        body.add(haggleRow).align(Align.center).padBottom(6f).row();
        body.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
        designW = window.getWidth();
        designH = window.getHeight();
        attachResizeAndHover();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * Integrator seam for drop_ground precedence, mirroring
     * ContainerWindow: wire to {@code dragAndDrop::isOnDragAndDrop}
     * once this screen gains a DragAndDrop. While it reports an
     * active item drag, border hover sets no resize cursor and
     * border drags propose no resize. Unwired, no item drag is
     * ever active here (the default supplier is {@code () -> false}).
     */
    public void setItemDragActiveSupplier(BooleanSupplier itemDragActive) {
        this.itemDragActive = Objects.requireNonNull(itemDragActive, "itemDragActive");
    }

    private float stageW() {
        var stage = window.getStage();
        return stage != null ? stage.getWidth() : lastStageW;
    }

    private float stageH() {
        var stage = window.getStage();
        return stage != null ? stage.getHeight() : lastStageH;
    }

    // Design-pack floor (see onResize): the packed size of the
    // COLUMN_WIDTH lists plus the fixed rows, captured at
    // construction. This is the resize floor, not the current
    // packed pref: relayout sizes the list cells to the last
    // budget, so the packed pref follows the current (possibly
    // grown) frame and would floor a shrink at the grown size.
    private float minWindowWidth() {
        return designW;
    }

    private float minWindowHeight() {
        return designH;
    }

    // MW_Window border hover + drag (openmw_windows.skin.xml
    // MW_Window outer/inner border Action widgets :466-535
    // @ f4bec41; engine WindowChrome.zoneAt/resizeListener).
    // Hover maps the zone through MwCursors.cursorForZone and
    // restores the arrow when leaving the zones; suppressed
    // entirely while an item drag is active (drop_ground wins).
    // Drag proposals are applied by applyResize.
    //
    // This window also carries a bubble-phase move drag in
    // setSettingsStore, and one border press must not start two
    // gestures: the resize listener and the guard are capture
    // listeners, in that order, so a border press records the
    // resize grab and then stops before the bubble phase.
    // Interior presses pass through untouched.
    private void attachResizeAndHover() {
        window.addCaptureListener(WindowChrome.resizeListener(window,
                this::minWindowWidth, this::minWindowHeight,
                this::stageW, this::stageH, this::applyResize));
        window.addCaptureListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (button != 0 || itemDragActive.getAsBoolean()) {
                    return false;
                }
                if (WindowChrome.zoneAt(x, y, window.getWidth(), window.getHeight())
                        == WindowChrome.Edge.NONE) {
                    return false;
                }
                event.stop();
                return true;
            }
        });
        window.addListener(new InputListener() {
            @Override
            public boolean mouseMoved(InputEvent event, float x, float y) {
                boolean dragging = itemDragActive.getAsBoolean();
                if (dragging) {
                    hoverCursor = null;
                    return false;
                }
                String name = hoverCursorAt(x, y, false);
                if (name != null) {
                    MwCursors.set(name);
                    hoverCursor = name;
                } else if (hoverCursor != null) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
                return false;
            }

            @Override
            public void exit(InputEvent event, float x, float y, int pointer,
                             com.badlogic.gdx.scenes.scene2d.Actor fromActor) {
                if (pointer == -1 && hoverCursor != null && !itemDragActive.getAsBoolean()) {
                    MwCursors.set("arrow");
                    hoverCursor = null;
                }
            }
        });
    }

    /**
     * Pure hover decision for a window-local point: the resize
     * pointer name for the border zone there, or null in the
     * interior and while an item drag is active (drop_ground
     * precedence). Uses the window's current size.
     */
    String hoverCursorAt(float localX, float localY, boolean dragActive) {
        return MwCursors.cursorForZone(
                WindowChrome.zoneAt(localX, localY, window.getWidth(), window.getHeight()),
                dragActive);
    }

    // Applies one engine resize proposal. The design pack (the
    // COLUMN_WIDTH lists plus the fixed rows, the onResize floor
    // below) is the floor and the stage the ceiling. The four
    // lists fill the frame through relayoutLists (upstream ItemView
    // Left Top Stretch, openmw_trade_window.layout:52 @ f4bec41),
    // so they use the grown frame. The accepted rect persists
    // through the same WindowRectStore the move drag uses, and the
    // cached winSettings follow it, so the next onResize loads the
    // grown rect instead of snapping back. Ignored while an item
    // drag is active.
    void applyResize(WindowChrome.Edge zone, float x, float y, float w, float h) {
        if (itemDragActive.getAsBoolean()) {
            return;
        }
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f) {
            return;
        }
        float cw = clampUserSize(w, minWindowWidth(), sw);
        float ch = clampUserSize(h, minWindowHeight(), sh);
        userW = cw;
        userH = ch;
        relayoutLists(cw, ch);
        window.setSize(cw, ch);
        window.setPosition(WindowChrome.clampX(x, cw, sw), WindowChrome.clampY(y, ch, sh));
        window.invalidateHierarchy();
        window.validate();
        body.validate();
        persistResizeRect(sw, sh);
    }

    // Explicit list budgets for a grown frame (the
    // ContainerWindow.relayoutItemView pattern): the frame nests the
    // body table inside the window table, and the body's expand
    // distribution alone does not resize the list cells in the same
    // pass, so each column takes half the frame width minus the
    // fixed overhead the design pack already accounts for
    // (COLUMN_WIDTH columns at the floor), and the goods/pile lists
    // split the height change in their design ratio.
    private void relayoutLists(float cw, float ch) {
        if (stockCell == null || designW <= 0f || designH <= 0f) {
            return;
        }
        float overheadW = designW - (2f * COLUMN_WIDTH + 12f);
        float colW = Math.max(40f, (cw - overheadW - 12f) / 2f);
        float excessH = ch - designH;
        float flexH = LIST_HEIGHT + PILE_HEIGHT;
        float goodsH = Math.max(56f, LIST_HEIGHT + excessH * LIST_HEIGHT / flexH);
        float pileH = Math.max(28f, PILE_HEIGHT + excessH * PILE_HEIGHT / flexH);
        stockCell.width(colW).height(goodsH);
        yoursCell.width(colW).height(goodsH);
        buyPileCell.width(colW).height(pileH);
        sellPileCell.width(colW).height(pileH);
    }

    private void persistResizeRect(float sw, float sh) {
        if (rectStore == null) {
            return;
        }
        var fractions = WindowChrome.toFractions(
                window.getX(), window.getY(), window.getWidth(), window.getHeight(), sw, sh);
        rectStore.save("barter", fractions);
        if (winSettings != null) {
            winSettings = new io.github.jvmmw.settings.WindowRectSettings.WindowSettings(
                    new io.github.jvmmw.settings.WindowRectSettings.WindowRect(
                            fractions.x(), fractions.y(), fractions.w(), fractions.h()),
                    winSettings.maximized(), false);
        }
    }

    private static float clampUserSize(float proposed, float floor, float stage) {
        float f = Math.min(Math.max(0f, floor), stage);
        return Math.min(stage, Math.max(proposed, f));
    }

    /**
     * Feed the haggle row its settling numbers: the signed
     * merchant (list-price) net of both piles and both gold
     * purses. The first call seats the offer at the merchant
     * price; later calls carry the player's adjustment over by
     * the merchant change, as upstream (tradewindow.cpp:641-644
     * @ f4bec41). Until this is called the offer steps without a
     * gold clamp.
     */
    public void setHaggleContext(int merchantOffer, int playerGold, int merchantGold) {
        int previousMerchantOffer = haggleMerchantOffer;
        haggleMerchantOffer = merchantOffer;
        hagglePlayerGold = playerGold;
        haggleMerchantGold = merchantGold;
        haggleSignedOffer = haggleContextSet
            ? BarterHaggleRules.retargetOffer(previousMerchantOffer, haggleSignedOffer, merchantOffer,
                playerGold, merchantGold)
            : BarterHaggleRules.clampOffer(merchantOffer, playerGold, merchantGold);
        haggleContextSet = true;
        syncOfferField();
    }

    /** The standing signed player offer (negative: buying). */
    public int haggleOffer() {
        return haggleSignedOffer;
    }

    /** Set the offer by amount on its current side; a zero amount clears it to even. */
    public void setHaggleOfferMagnitude(int magnitude) {
        haggleSignedOffer = clampHaggle(BarterHaggleRules.withMagnitude(haggleSignedOffer, magnitude));
        syncOfferField();
    }

    private int clampHaggle(int signedOffer) {
        return BarterHaggleRules.clampOffer(signedOffer,
            haggleContextSet ? hagglePlayerGold : Integer.MAX_VALUE,
            haggleContextSet ? haggleMerchantGold : Integer.MAX_VALUE);
    }

    private void stepHaggleOffer(boolean increase) {
        syncOfferFromField();
        haggleSignedOffer = BarterHaggleRules.stepOffer(haggleSignedOffer, increase,
            haggleContextSet ? hagglePlayerGold : Integer.MAX_VALUE,
            haggleContextSet ? haggleMerchantGold : Integer.MAX_VALUE);
        syncOfferField();
    }

    private void syncOfferFromField() {
        haggleSignedOffer = clampHaggle(
            BarterHaggleRules.parseEnteredOffer(offerField.getText(), haggleSignedOffer));
    }

    private void syncOfferField() {
        offerField.setText(Integer.toString(BarterHaggleRules.magnitudeOf(haggleSignedOffer)));
    }

    private void resetHaggleOffer() {
        haggleSignedOffer = 0;
        haggleMerchantOffer = 0;
        haggleContextSet = false;
        syncOfferField();
    }

    @Override
    public void onExit() {
        resetHaggleOffer();
        if (listener != null) {
            listener.onPaneClosed();
        }
    }

    /**
     * Show the merchant's stock, your goods, and both piles. Row
     * order matches the given lists.
     */
    public void show(String merchantName,
                     List<String> stockRows, List<String> yourRows,
                     List<String> buyPileRows, List<String> sellPileRows,
                     String yourGoldText, String merchantGoldText, String balanceText, String statusText,
                     Skin skin) {
        titlePlate.setText(merchantName);
        yourGold.setText(yourGoldText);
        merchantGold.setText(merchantGoldText);
        balance.setText(balanceText);
        status.setText(statusText);

        stock.clear();
        if (stockRows.isEmpty()) {
            stock.add(new Label("Nothing for sale.", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < stockRows.size(); i++) {
                final int index = i;
                TextButton row = new TextButton(stockRows.get(i), skin);
                row.getLabel().setAlignment(Align.left);
                row.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onBuyRow(index);
                        }
                    }
                });
                stock.add(row).align(Align.left).expandX().padLeft(4f).row();
            }
        }

        yours.clear();
        if (yourRows.isEmpty()) {
            yours.add(new Label("You carry nothing.", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < yourRows.size(); i++) {
                final int index = i;
                TextButton row = new TextButton(yourRows.get(i), skin);
                row.getLabel().setAlignment(Align.left);
                row.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onSellRow(index);
                        }
                    }
                });
                yours.add(row).align(Align.left).expandX().padLeft(4f).row();
            }
        }

        buyPile.clear();
        if (buyPileRows.isEmpty()) {
            buyPile.add(new Label("Nothing yet.", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < buyPileRows.size(); i++) {
                final int index = i;
                TextButton row = new TextButton(buyPileRows.get(i), skin);
                row.getLabel().setAlignment(Align.left);
                row.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onPileRow(true, index);
                        }
                    }
                });
                buyPile.add(row).align(Align.left).expandX().padLeft(4f).row();
            }
        }

        sellPile.clear();
        if (sellPileRows.isEmpty()) {
            sellPile.add(new Label("Nothing yet.", skin)).align(Align.left).row();
        } else {
            for (int i = 0; i < sellPileRows.size(); i++) {
                final int index = i;
                TextButton row = new TextButton(sellPileRows.get(i), skin);
                row.getLabel().setAlignment(Align.left);
                row.addListener(new ChangeListener() {
                    @Override
                    public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                        if (listener != null) {
                            listener.onPileRow(false, index);
                        }
                    }
                });
                sellPile.add(row).align(Align.left).expandX().padLeft(4f).row();
            }
        }

        // Nothing piled means nothing to haggle over
        // (tradewindow.cpp:589-592 @ f4bec41); a standing typed
        // offer otherwise survives the rebuild untouched.
        if (buyPileRows.isEmpty() && sellPileRows.isEmpty()) {
            haggleSignedOffer = 0;
            haggleMerchantOffer = 0;
            syncOfferField();
        }

        window.pack();
        // Content size changed: re-anchor at the fraction rect.
        // pack() shrinks the frame back to the content pref, losing
        // a user-grown size until the next onResize re-applies it;
        // re-apply here when no stage size is known yet, as
        // CharacterScreen's fallback show does.
        if (lastStageW > 0f) {
            onResize(lastStageW, lastStageH);
        } else {
            applyUserSizeAfterPack();
        }
    }

    // User size after a pack (see show): the grown size clamped
    // [design pack, stage], unless the maximized tracked rect wins.
    private void applyUserSizeAfterPack() {
        float sw = stageW();
        float sh = stageH();
        if (sw <= 0f || sh <= 0f || (userW <= 0f && userH <= 0f)) {
            return;
        }
        if (winSettings != null && winSettings.isMaximized()) {
            return;
        }
        float cw = userW > 0f
            ? clampUserSize(userW, minWindowWidth(), sw) : window.getWidth();
        float ch = userH > 0f
            ? clampUserSize(userH, minWindowHeight(), sh) : window.getHeight();
        if (cw != window.getWidth() || ch != window.getHeight()) {
            window.setSize(cw, ch);
            relayoutLists(cw, ch);
            window.validate();
            body.validate();
        }
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.BARTER);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        rectStore = new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.BARTER);
        window.addListener(WindowChrome.dragListener(window,
            rectStore, "barter",
            () -> window.getStage() == null ? 0f : window.getStage().getWidth(),
            () -> window.getStage() == null ? 0f : window.getStage().getHeight()));
    }

    private io.github.jvmmw.settings.WindowRectSettings.WindowRect windowRect() {
        return winSettings != null
            ? io.github.jvmmw.settings.WindowRectSettings.activeRect(winSettings)
            : io.github.jvmmw.settings.WindowRectSettings.activeRect(
                io.github.jvmmw.settings.WindowRectSettings.load(null, io.github.jvmmw.settings.WindowRectSettings.Window.BARTER));
    }

    /** Center the pane for this stage size. */
    public void onResize(float stageWidth, float stageHeight) {
        lastStageW = stageWidth;
        lastStageH = stageHeight;
        // Budget the list cells for the size this resize honors
        // before packing, so packFit packs around them instead of
        // around the last (possibly grown) budgets: a user-grown
        // size (applyResize) clamped [design pack, stage], else
        // the design pack capped by the stage. A maximized tracked
        // rect still wins (mirrors ContainerWindow.onResize).
        boolean maximized = winSettings != null && winSettings.isMaximized();
        boolean hasUser = !maximized && (userW > 0f || userH > 0f);
        float budgetW = hasUser && userW > 0f
            ? clampUserSize(userW, minWindowWidth(), stageWidth)
            : Math.min(Math.max(0f, stageWidth), Math.max(0f, designW));
        float budgetH = hasUser && userH > 0f
            ? clampUserSize(userH, minWindowHeight(), stageHeight)
            : Math.min(Math.max(0f, stageHeight), Math.max(0f, designH));
        relayoutLists(budgetW, budgetH);
        UiWindow.packFit(window, stageWidth, stageHeight, minWindowWidth(), minWindowHeight());
        // Border-resize adoption: re-apply a user-grown size after
        // packFit (which packs back to the design pack) unless the
        // maximized rect wins.
        if (hasUser) {
            float cw = userW > 0f
                ? clampUserSize(userW, minWindowWidth(), stageWidth) : window.getWidth();
            float ch = userH > 0f
                ? clampUserSize(userH, minWindowHeight(), stageHeight) : window.getHeight();
            if (cw != window.getWidth() || ch != window.getHeight()) {
                window.setSize(cw, ch);
                relayoutLists(cw, ch);
                window.validate();
                body.validate();
            }
        }
        // Tracked-window anchor (settings-default.cfg:827-830 barter
        // x/y/w/h .6/.27/.38/.63 via trackWindow @ f4bec41): position
        // only; the outer size packs to content floored at the
        // design pack and the lists fill it through relayoutLists.
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
    }
}
