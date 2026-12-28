package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiWindow;

import io.github.sosgames.engine.ui.WindowChrome;

import io.github.sosgames.engine.ui.UiScreen;

import io.github.sosgames.engine.ui.TitlePlate;

import io.github.sosgames.engine.ui.Divider;

import io.github.sosgames.engine.ui.UiScale;

import com.badlogic.gdx.scenes.scene2d.Group;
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

/**
 * Barter pane: merchant stock and your goods side by side, the buy
 * and sell piles under them, gold totals, an offer row for haggling
 * over the pile total, and Offer and Cancel. The app owns the stock,
 * goods, and piles; this screen only shows row labels and reports
 * clicks. Rows are pushed in on show (rebuild on show only, never
 * per frame).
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
        leftColumn.add(stockList).width(COLUMN_WIDTH).height(LIST_HEIGHT)
            .expandY().minHeight(56f);

        Table rightColumn = new Table(skin);
        rightColumn.add(new Label("Yours", skin)).align(Align.left).expandX().padBottom(4f).row();
        rightColumn.add(yourList).width(COLUMN_WIDTH).height(LIST_HEIGHT)
            .expandY().minHeight(56f);

        Table columns = new Table(skin);
        columns.add(leftColumn).expandY().fillY();
        columns.add(rightColumn).padLeft(12f).expandY().fillY();

        Table buyColumn = new Table(skin);
        buyColumn.add(new Label("Buying:", skin)).align(Align.left).expandX().padBottom(4f).row();
        buyColumn.add(buyPileList).width(COLUMN_WIDTH).height(PILE_HEIGHT)
            .expandY().minHeight(28f);

        Table sellColumn = new Table(skin);
        sellColumn.add(new Label("Selling:", skin)).align(Align.left).expandX().padBottom(4f).row();
        sellColumn.add(sellPileList).width(COLUMN_WIDTH).height(PILE_HEIGHT)
            .expandY().minHeight(28f);

        Table piles = new Table(skin);
        piles.add(buyColumn).expandY().fillY();
        piles.add(sellColumn).padLeft(12f).expandY().fillY();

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
        body.add(columns).expandY().fillY().padBottom(8f).row();
        body.add(piles).expandY().fillY().padBottom(8f).row();
        body.add(gold).fillX().padBottom(2f).row();
        body.add(balance).align(Align.center).padBottom(2f).row();
        body.add(status).align(Align.center).padBottom(6f).row();
        body.add(haggleRow).align(Align.center).padBottom(6f).row();
        body.add(buttons).align(Align.center);
        window.pack();
        ((Group) root()).addActor(window);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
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
        if (lastStageW > 0f) {
            onResize(lastStageW, lastStageH);
        }
    }

    // Tracked-window rects from [Windows] settings (windowmanagerimp.cpp:1924-1940 @ f4bec41); null = shipped defaults.
    private io.github.jvmmw.settings.WindowRectSettings.WindowSettings winSettings;

    /** Load this window's rects once; never reloaded on resize. */
    public void setSettingsStore(io.github.jvmmw.settings.SettingsStore store) {
        winSettings = io.github.jvmmw.settings.WindowRectSettings.load(store, io.github.jvmmw.settings.WindowRectSettings.Window.BARTER);
        // Non-button areas drag the window; release persists the regular rect (windowmanagerimp.cpp:1962-1986 @ f4bec41).
        window.addListener(WindowChrome.dragListener(window,
            new WindowRectStore(store, io.github.jvmmw.settings.WindowRectSettings.Window.BARTER), "barter",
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
        UiWindow.packFit(window, stageWidth, stageHeight);
        // Tracked-window anchor (settings-default.cfg:827-830 barter
        // x/y/w/h .6/.27/.38/.63 via trackWindow @ f4bec41): position
        // only; the fixed content size does not stretch to the rect.
        var trackedRect = windowRect();
        float[] rect = UiScale.fractionRect(new io.github.sosgames.engine.core.WindowRect(trackedRect.x(), trackedRect.y(), trackedRect.w(), trackedRect.h()), stageWidth, stageHeight);
        float wx = Math.max(0f, Math.min(rect[0], stageWidth - window.getWidth()));
        float wy = Math.max(0f, Math.min(rect[1] + rect[3] - window.getHeight(),
            stageHeight - window.getHeight()));
        window.setPosition(wx, wy, Align.bottomLeft);
    }
}
