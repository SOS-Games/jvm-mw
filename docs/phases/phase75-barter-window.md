# Phase 75 — Barter window from dialogue

Status: DONE (implemented and tested headless; awaiting the
user's in-game test below). Follows [phase 74](phase74-barter-data-prices.md) and
the slice plan in [trading-services.md](../trading-services.md).
Layout follows OpenMW/Morrowind barter: two item lists (merchant
stock, your goods), gold on both sides, a trade pile, and
Offer/Cancel buttons. Native-size styling like every pane.

## Change

### Entry from dialogue

- When an actor's services flag has any AllItems bit, the topic
  list gains a final **Barter** entry (OpenMW adds it the same
  way). Picking it opens the barter window for that actor;
  closing returns to the dialogue (the conversation stays open
  underneath, as in Morrowind).
- `jvmmw.debug.mercantile=<n>` feeds the player's mercantile in
  prices (phase 74). F3 shows `barter=<actor id>` while open.

### Window (`BarterScreen`, app owns state)

- Title is the merchant's name. Left list: sellable stock rows
  "Name (count) — Xg" (buy price). Right list: your goods rows
  "Name (count) — Xg" (sell price). Clicking a row adds one
  unit to the trade pile; clicking a pile row removes one.
  Pile rows show at the bottom of their side with the running
  total per side.
- Gold labels: "Your gold: N" and "Name's gold: M". Balance line
  shows the computed total (positive: merchant owes you after
  selling past buying). **Offer** executes the pile through the
  phase 74 transfers: success closes back to dialogue with a
  thank-you line appended to the history; failure (gold short
  on either side) keeps the window and says why in a status
  line. **Cancel** discards the pile and returns to dialogue.
- Haggling above/below the computed balance is a later slice;
  the balance here is always the computed one.

### State (app-owned)

- Per-actor merchant stock counts and gold pool, seeded from
  the NPC record on first trade, kept for the session. Bought
  items leave stock and join your list; sold items do the
  reverse. Your gold is the `gold_001` count in the taken-items
  list; trades add/remove those units like any item.
- Preview: `ui barter` launcher mode with sample stock and
  goods; capture in `uitest/ui-barter.png` with pixel bands.

## Expected effect (to verify in game)

- A Seyda Neen trader's Barter entry opens the window with real
  stock, counts, and prices. Buying a weapon moves gold both
  ways and shows in inventory (F3 toggle). Selling loot until
  the merchant's gold runs out refuses cleanly with a reason.
- A non-merchant (no services bits) never shows Barter.

## Tests

1. `:core:test` full pass including barter pixel bands.
2. Rule tests from phase 74 cover the transfer math the window
   calls.

## In-game test (user runs it; F3 dump is the confirmation signal)

1. Trader in Seyda Neen: Barter opens, buy one item (gold and
   stock move, item in inventory list), sell one back.
2. Drain the merchant's gold by selling: Offer refuses with a
   reason line, nothing changes.
3. Non-merchant talk: no Barter entry. `glError=0`;
   `barter=` in F3 only while the window is open.

## Non-goals

Haggle adjustments, quantity entry beyond click-per-unit,
training/repair/spellmaking verbs, restocking, and stolen-goods
rules (crime row).

## Landing checklist

- [x] Barter entry in dialogue gated by services bits.
- [x] `BarterScreen` pile window wired to phase 74 rules.
- [x] Per-actor stock/gold stores; preview capture + pixel test.
- [x] `:core:test` and compile pass; trading doc updated.
- [ ] Committed and pushed after the user confirms in-game.
