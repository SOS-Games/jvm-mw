# Parity ledger: apps/openmw/mwgui/tradewindow.cpp (barter scope)

OpenMW commit: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md).

Scope note: this ledger covers only the barter offer functions of this file.
The rest is window layout and widget wiring, which has no headless parity
meaning. Vanilla GMST values were read from the installed Morrowind.esm.

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| getEffectiveValue (anonymous namespace) | 38-46 | JvmMwApp.barterBaseValue (record value only) | DIFFERS: OpenMW scales the base value by normalized item health; Java items carry no condition, so the factor is 1. Blocked on the item condition model (see combat ledger) |
| haggle (anonymous namespace) | 48-116 | BarterRules.haggle and mercantileSkillGain, gated in JvmMwApp.offerBarter against the derived disposition | DIFFERS: acceptance roll and gain math ported literally and wired, and the gain now feeds skill progression; the Java offer always equals the merchant offer because the Java window has no gold haggle input, so the roll never engages and the gain scale stays 0 |
| TradeWindow::onOfferButtonClicked | 388-481 | JvmMwApp.offerBarter | DIFFERS: gold affordability checks and transfers match; the stolen-item confiscation check (lines 428-445) is missing because Java tracks no item ownership, and refusal feedback is a status line instead of the sNotifyMessage9 message box |
| TradeWindow::onOfferSubmitted | 381-386 | None | SKIPPED: Java has no count-dialog gold haggle input; offers are the pile totals at list price |
| TradeWindow::updateOffer | 608-645 | BarterRules.buyPrice and sellPrice caps (75 percent of base, applied per unit at charge time) | DIFFERS: the caps are ported; OpenMW applies them to borrowed item stacks in the offer total while Java charges them per unit, and Java has no borrowed-stack model |
| TradeWindow::getMerchantGold | 655-659 | JvmMwApp.merchantGoldNow over merchantGoldStore | PORTED: the merchant gold pool round-trips through one store, seeded from the record gold or the merchantGold debug override |

Counts for this scoped ledger (6 rows): PORTED 1, DIFFERS 4, SKIPPED 1, MISSING 0.
