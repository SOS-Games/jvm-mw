# Parity ledger: apps/openmw/mwmechanics/enchanting.cpp

OpenMW pin: `f4bec41444214a7903bebd178389ca22ca13f646` (tag openmw-0.51.0).
Tracker: [missing-items.md](missing-items.md). Companion:
[recharge](apps_openmw_mwmechanics_recharge.cpp.md),
[spellcasting](apps_openmw_mwmechanics_spellcasting.cpp.md).

Crafting gains slice (Dec 2026): `create` self mode now spends the gem
before the roll (`getEnchantChance() <= roll0to99` fails), trains
Enchant_CreateMagicItem on success, and plays the dialog sounds and
messages (enchantingdialog.cpp:374-383) in both modes. Service mode is
unchanged apart from the shared success feedback (the enchanter trains,
never the player, upstream 87-88).

| OpenMW function | Lines | Java location | Status |
|---|---|---|---|
| Enchanting (ctor) | 23-29 | EnchantingScreen state | PORTED |
| setOldItem | 31-42 | EnchantingScreen item state | PORTED |
| setNewItemName | 44-47 | EnchantingScreen name edit | PORTED |
| setEffect | 49-52 | EnchantingScreen effects list | PORTED |
| getCastStyle | 54-57 | EnchantingScreen castStyle | PORTED |
| setSoulGem | 59-62 | EnchantingScreen.setSoulGem/clearSoulGem | PORTED |
| create | 64-117 | JvmMwApp.applyEnchantingCreate (this slice) | DIFFERS: gem-first roll, gain, sounds and messages ported; batch counts above 1 (thrown/ammo) use the count for chance/price but apply a single item |
| nextCastStyle | 119-172 | EnchantingRules.nextCastStyle + screen sync | PORTED |
| getEffectCosts | 188-222 | EnchantingRules.effectCosts | PORTED |
| getEnchantPoints | 224-268 | EnchantingRules.enchantPoints | PORTED |
| getBaseCastCost | 270-276 | EnchantingRules.baseCastCost | PORTED |
| getEffectiveCastCost | 278-283 | EnchantingRules.effectiveCastCost | PORTED |
| getEnchantPrice | 285-305 | EnchantingRules.enchantPrice + enchantPriceOfferBase | PORTED |
| getGemCharge | 307-319 | EnchantingRules.gemCharge + JvmMwApp.soulValueOfGem | PORTED |
| getMaxEnchantValue | 321-330 | EnchantingRules.maxEnchantValue | PORTED |
| soulEmpty / itemEmpty | 331-339 | Screen gemPresent/itemPresent flags | PORTED |
| setSelfEnchanting | 341-344 | EnchantingScreen npcMode + JvmMwApp.pendingEnchantSelf | PORTED |
| setEnchanter | 346-351 | EnchantingScreen.open resets cast style | PORTED |
| getEnchantChance | 353-371 | EnchantingRules.enchantChance + EnchantingScreen.currentChance | PORTED |
| getEnchantItemsCount | 373-391 | EnchantingRules.enchantItemsCount (chance/price inputs; apply count DIFFERS, see create) | PORTED |
| getTypeMultiplier | 393-403 | EnchantingRules.typeMultiplier | PORTED |
| payForEnchantment | 405-417 | JvmMwApp spendGold + creditServiceMerchant | PORTED |

Counts: PORTED 21, DIFFERS 1, SKIPPED 0, MISSING 0.

| GMST or constant | Used in OpenMW at | Found in Java at |
|---|---|---|
| fEnchantmentChanceMult | getEnchantChance:361 | EnchantingRules.ENCHANTMENT_CHANCE_MULT |
| fEnchantmentConstantChanceMult | getEnchantChance:362 | EnchantingRules.ENCHANTMENT_CONSTANT_CHANCE_MULT |
| fEnchantmentMult | getMaxEnchantValue:329 | EnchantingRules (maxEnchantValue) |
| fEnchantmentValueMult | getEnchantPrice | EnchantingRules.ENCHANTMENT_VALUE_MULT |
| iSoulAmountForConstantEffect | nextCastStyle:127 | EnchantingRules.SOUL_AMOUNT_FOR_CONSTANT_EFFECT |
| sEnchantmentMenu12 | enchantingdialog.cpp:377 | gmstString (probed "You have successfully created an enchanted item") |
| sNotifyMessage34 | enchantingdialog.cpp:383 | gmstString (probed "The enchantment failed and your gem is destroyed.") |
