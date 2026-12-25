package io.github.jvmmw.ui;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import io.github.sosgames.engine.ui.UiTestSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Barter haggling: the signed player offer over the merchant
 * (list-price) net, the upstream accept/refuse gate through
 * {@link BarterHaggleRules} (tradewindow.cpp:48-116 @ f4bec41),
 * and the barter screen's offer row. Gold movement itself stays
 * with the app; these tests pin the amounts it would settle.
 */
class BarterHaggleRulesTest {
    private static final int AMPLE = 500;

    private static BarterHaggleRules.Terms terms(int disposition, int playerMercantile, int merchantMercantile) {
        return new BarterHaggleRules.Terms(disposition, playerMercantile, 0, 0,
            merchantMercantile, 0, 0, 1f, 1f, true);
    }

    // tradewindow.cpp:51-54 @ f4bec41: offering the merchant price
    // accepts without a roll, on both sides of the trade.
    @Test
    void atMerchantPriceAcceptsBothSides() {
        BarterHaggleRules.Outcome buying = BarterHaggleRules.evaluateAtMerchantOffer(
            -100, AMPLE, AMPLE, terms(50, 0, 0), 100);
        assertTrue(buying.accepted());
        assertEquals(-100, buying.playerOffer());
        assertEquals(-100, buying.merchantOffer());
        assertEquals(1, buying.dispositionDelta());
        assertEquals(0, buying.mercantileSkillGain());

        BarterHaggleRules.Outcome selling = BarterHaggleRules.evaluateAtMerchantOffer(
            100, AMPLE, AMPLE, terms(50, 0, 0), 100);
        assertTrue(selling.accepted());
        assertEquals(100, selling.playerOffer());
        assertEquals(1, selling.dispositionDelta());
        assertEquals(0, selling.mercantileSkillGain());
    }

    // tradewindow.cpp:69, :86-87 @ f4bec41: a 50 percent lowball is
    // d=50, x=-4*50+50=-150 at neutral terms, so every roll refuses
    // and the fail delta applies, on both sides.
    @Test
    void lowballRefusesWithFailDeltaBothSides() {
        BarterHaggleRules.Outcome buying = BarterHaggleRules.evaluate(
            -100, -50, AMPLE, AMPLE, terms(50, 0, 0), 1);
        assertFalse(buying.accepted());
        assertEquals(-50, buying.playerOffer());
        assertEquals(-1, buying.dispositionDelta());
        assertEquals(0, buying.mercantileSkillGain());

        BarterHaggleRules.Outcome selling = BarterHaggleRules.evaluate(
            100, 200, AMPLE, AMPLE, terms(50, 0, 0), 1);
        assertFalse(selling.accepted());
        assertEquals(200, selling.playerOffer());
        assertEquals(-1, selling.dispositionDelta());
        assertFalse(BarterHaggleRules.evaluate(
            100, 200, AMPLE, AMPLE, terms(50, 0, 0), 100).accepted());
    }

    // tradewindow.cpp:86-90 @ f4bec41: selling at 110 against 100
    // with mercantile 50 gives x=64 (roll 64 takes, 65 refuses) and
    // a 9 percent skill gain; buying at 90 against 100 gives x=60
    // and a 10 percent gain.
    @Test
    void haggleWithinRollAcceptsWithSkillGain() {
        BarterHaggleRules.Outcome sold = BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(50, 50, 0), 64);
        assertTrue(sold.accepted());
        assertEquals(1, sold.dispositionDelta());
        assertEquals(9, sold.mercantileSkillGain());
        BarterHaggleRules.Outcome soldRefused = BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(50, 50, 0), 65);
        assertFalse(soldRefused.accepted());
        assertEquals(-1, soldRefused.dispositionDelta());
        assertEquals(0, soldRefused.mercantileSkillGain());

        BarterHaggleRules.Outcome bought = BarterHaggleRules.evaluate(
            -100, -90, AMPLE, AMPLE, terms(50, 50, 0), 60);
        assertTrue(bought.accepted());
        assertEquals(10, bought.mercantileSkillGain());
        assertFalse(BarterHaggleRules.evaluate(
            -100, -90, AMPLE, AMPLE, terms(50, 50, 0), 61).accepted());
    }

    // tradewindow.cpp:413-426 @ f4bec41 gold limits: the settled
    // amount never exceeds the purse that pays it, and never goes
    // negative, whatever the player typed.
    @Test
    void clampsNeverNegativeOrAboveGold() {
        assertEquals(-120, BarterHaggleRules.clampOffer(-500, 120, 50));
        assertEquals(50, BarterHaggleRules.clampOffer(500, 120, 50));
        assertEquals(0, BarterHaggleRules.clampOffer(0, 120, 50));
        assertEquals(0, BarterHaggleRules.clampOffer(-5, -10, 50));
        assertEquals(Integer.MAX_VALUE, BarterHaggleRules.magnitudeOf(Integer.MIN_VALUE));
        assertEquals(5, BarterHaggleRules.magnitudeOf(-5));

        BarterHaggleRules.Outcome overpay = BarterHaggleRules.evaluate(
            -100, -9999, 150, AMPLE, terms(50, 0, 0), 100);
        assertEquals(-150, overpay.playerOffer());
        assertTrue(overpay.accepted());
        assertEquals(0, overpay.mercantileSkillGain());

        BarterHaggleRules.Outcome underAsk = BarterHaggleRules.evaluate(
            100, 9999, AMPLE, 80, terms(50, 0, 0), 100);
        assertEquals(80, underAsk.playerOffer());
        assertTrue(underAsk.accepted());
    }

    // tradewindow.cpp:71, :83 @ f4bec41: the derived disposition is
    // always a number (the app falls back to a base of 50 for an
    // unknown NPC), and 0 is a real reading whose term is -50:
    // selling 110 vs 100 at zero skill gives x=-36 at disposition
    // 0, x=14 at 50, x=64 at 100 (150 clamps to 100 upstream).
    // Creatures refuse above their price and never move
    // disposition (:57-60, :450-456).
    @Test
    void dispositionZeroReadsAsMinusFiftyAndCreaturesHold() {
        assertFalse(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(0, 0, 0), 1).accepted());
        assertEquals(-1, BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(0, 0, 0), 1).dispositionDelta());
        assertTrue(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(50, 0, 0), 14).accepted());
        assertFalse(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(50, 0, 0), 15).accepted());
        assertTrue(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(100, 0, 0), 64).accepted());
        assertTrue(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(150, 0, 0), 64).accepted());
        assertFalse(BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, terms(150, 0, 0), 65).accepted());

        BarterHaggleRules.Terms creature = new BarterHaggleRules.Terms(
            50, 0, 0, 0, 0, 0, 0, 1f, 1f, false);
        BarterHaggleRules.Outcome refused = BarterHaggleRules.evaluate(
            100, 110, AMPLE, AMPLE, creature, 1);
        assertFalse(refused.accepted());
        assertEquals(0, refused.dispositionDelta());
        BarterHaggleRules.Outcome atPrice = BarterHaggleRules.evaluateAtMerchantOffer(
            100, AMPLE, AMPLE, creature, 1);
        assertTrue(atPrice.accepted());
        assertEquals(0, atPrice.dispositionDelta());
    }

    // tradewindow.cpp:542-576 @ f4bec41: the steppers move the
    // signed balance away from zero on increase (deeper negative
    // when buying), the edit box keeps the current side and a
    // zero result restores the standing offer, and pile changes
    // retarget by the merchant difference (:641-644).
    @Test
    void steppingTypingAndRetargeting() {
        assertEquals(-101, BarterHaggleRules.stepOffer(-100, true, AMPLE, AMPLE));
        assertEquals(-99, BarterHaggleRules.stepOffer(-100, false, AMPLE, AMPLE));
        assertEquals(101, BarterHaggleRules.stepOffer(100, true, AMPLE, AMPLE));
        assertEquals(99, BarterHaggleRules.stepOffer(100, false, AMPLE, AMPLE));
        assertEquals(1, BarterHaggleRules.stepOffer(0, true, AMPLE, AMPLE));
        assertEquals(-1, BarterHaggleRules.stepOffer(0, false, AMPLE, AMPLE));
        assertEquals(-120, BarterHaggleRules.stepOffer(-120, true, 120, 50));
        assertEquals(50, BarterHaggleRules.stepOffer(50, true, 120, 50));

        assertEquals(-50, BarterHaggleRules.parseEnteredOffer("50", -100));
        assertEquals(50, BarterHaggleRules.parseEnteredOffer("50", 100));
        assertEquals(50, BarterHaggleRules.parseEnteredOffer("50", 0));
        assertEquals(-100, BarterHaggleRules.parseEnteredOffer("0", -100));
        assertEquals(100, BarterHaggleRules.parseEnteredOffer("abc", 100));
        assertEquals(100, BarterHaggleRules.parseEnteredOffer("", 100));
        assertEquals(100, BarterHaggleRules.parseEnteredOffer(null, 100));
        assertEquals(-25, BarterHaggleRules.parseEnteredOffer("-25", 100));

        assertEquals(-80, BarterHaggleRules.withMagnitude(-100, 80));
        assertEquals(80, BarterHaggleRules.withMagnitude(100, 80));
        assertEquals(80, BarterHaggleRules.withMagnitude(0, 80));
        assertEquals(0, BarterHaggleRules.withMagnitude(-100, 0));
        assertEquals(80, BarterHaggleRules.withMagnitude(100, -80));

        assertEquals(-100, BarterHaggleRules.retargetOffer(-100, -80, -120, AMPLE, AMPLE));
        assertEquals(-20, BarterHaggleRules.retargetOffer(-100, -80, -40, AMPLE, AMPLE));
        assertEquals(105, BarterHaggleRules.retargetOffer(100, 110, 100, AMPLE, 105));
    }

    private static BarterScreen.Listener recordingListener(AtomicInteger haggleSigned, AtomicBoolean offered) {
        return new BarterScreen.Listener() {
            @Override
            public void onBuyRow(int index) {
            }

            @Override
            public void onSellRow(int index) {
            }

            @Override
            public void onPileRow(boolean buying, int index) {
            }

            @Override
            public void onOffer() {
                offered.set(true);
            }

            @Override
            public void onHaggleOffer(int signedOffer) {
                haggleSigned.set(signedOffer);
            }

            @Override
            public void onCancel() {
            }

            @Override
            public void onPaneClosed() {
            }
        };
    }

    private static TextField offerField(BarterScreen barter) {
        return UiTestSupport.findAll(barter.root(), TextField.class).stream()
            .findFirst().orElseThrow(() -> new AssertionError("barter: no offer field"));
    }

    private static TextButton stepButton(BarterScreen barter, String text) {
        return UiTestSupport.findAll(barter.root(), TextButton.class).stream()
            .filter(b -> text.equals(String.valueOf(b.getText())))
            .findFirst().orElseThrow(() -> new AssertionError("barter: no " + text + " button"));
    }

    private static void showWithBuyPile(BarterScreen barter, Skin skin) {
        barter.show("Sellus Gravius",
            List.of("Iron Sword - 100"), List.of("Bread - 5"),
            List.of("Iron Sword - 100"), List.of(),
            "Your gold: 500", "Sellus Gravius's gold: 200", "You owe 100g", "", skin);
        UiTestSupport.layout(barter);
    }

    // The offer row seats at the merchant price, steps per
    // tradewindow.cpp:552-576 @ f4bec41, reports the signed offer
    // on Haggle, and leaves the list-price Offer click untouched.
    @Test
    void haggleRowSeatsStepsAndReportsSignedOffer() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        AtomicInteger haggleSigned = new AtomicInteger(Integer.MIN_VALUE);
        AtomicBoolean offered = new AtomicBoolean(false);
        barter.setListener(recordingListener(haggleSigned, offered));
        showWithBuyPile(barter, skin);

        barter.setHaggleContext(-100, AMPLE, 200);
        assertEquals(-100, barter.haggleOffer());
        assertEquals("100", offerField(barter).getText());

        UiTestSupport.click(stepButton(barter, "+"));
        assertEquals(-101, barter.haggleOffer());
        UiTestSupport.click(stepButton(barter, "-"));
        assertEquals(-100, barter.haggleOffer());

        barter.setHaggleOfferMagnitude(80);
        assertEquals(-80, barter.haggleOffer());
        assertEquals("80", offerField(barter).getText());

        UiTestSupport.click(UiTestSupport.button(barter.root(), "Haggle"));
        assertEquals(-80, haggleSigned.get());

        UiTestSupport.click(UiTestSupport.button(barter.root(), "Offer"));
        assertTrue(offered.get());
    }

    // A typed amount reaches the Haggle button on the current
    // (selling) side, tradewindow.cpp:537-550 @ f4bec41.
    @Test
    void typedAmountReachesHaggleButton() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        AtomicInteger haggleSigned = new AtomicInteger(Integer.MIN_VALUE);
        barter.setListener(recordingListener(haggleSigned, new AtomicBoolean(false)));
        showWithBuyPile(barter, skin);
        barter.setHaggleContext(100, AMPLE, AMPLE);

        offerField(barter).setText("120");
        UiTestSupport.click(UiTestSupport.button(barter.root(), "Haggle"));
        assertEquals(120, haggleSigned.get());
    }

    // tradewindow.cpp:589-592 @ f4bec41: empty piles seat the
    // balance at zero, and the next context retargets from there.
    @Test
    void emptyPilesResetTheOffer() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        barter.setListener(recordingListener(new AtomicInteger(), new AtomicBoolean(false)));
        showWithBuyPile(barter, skin);
        barter.setHaggleContext(-100, AMPLE, AMPLE);
        barter.setHaggleOfferMagnitude(80);
        assertEquals(-80, barter.haggleOffer());

        barter.show("Sellus Gravius",
            List.of("Iron Sword - 100"), List.of("Bread - 5"),
            List.of(), List.of(),
            "Your gold: 500", "Sellus Gravius's gold: 200", "Evened up", "", skin);
        assertEquals(0, barter.haggleOffer());

        barter.setHaggleContext(-40, AMPLE, AMPLE);
        assertEquals(-40, barter.haggleOffer());
    }

    // Until the app overrides onHaggleOffer, the Haggle button
    // falls back to the list-price Offer path unchanged.
    @Test
    void defaultHaggleListenerFallsBackToOffer() {
        Skin skin = UiTestSupport.testSkin();
        BarterScreen barter = new BarterScreen(skin, null, null);
        AtomicBoolean offered = new AtomicBoolean(false);
        barter.setListener(new BarterScreen.Listener() {
            @Override
            public void onBuyRow(int index) {
            }

            @Override
            public void onSellRow(int index) {
            }

            @Override
            public void onPileRow(boolean buying, int index) {
            }

            @Override
            public void onOffer() {
                offered.set(true);
            }

            @Override
            public void onCancel() {
            }

            @Override
            public void onPaneClosed() {
            }
        });
        showWithBuyPile(barter, skin);
        barter.setHaggleContext(-100, AMPLE, AMPLE);
        barter.setHaggleOfferMagnitude(80);

        UiTestSupport.click(UiTestSupport.button(barter.root(), "Haggle"));
        assertTrue(offered.get());
    }
}
