package io.github.jvmmw.actor;

import io.github.jvmmw.esm.CombatRules;
import io.github.jvmmw.esm.ItemUnit;

import java.util.Map;

/**
 * NPC victim gear wear over one landed hit: the unarmed-creature
 * armor exemption and the weighted random-slot armor pick over an
 * actor's worn units. The wear amounts themselves stay in
 * {@link WearRules} (combat.cpp:150-156, :410-444 @ f4bec41), so
 * this class adds only the event routing WearRules does not own:
 * whether the hit may wear armor at all, which worn slot the roll
 * lands on, and the application to that one unit. The break
 * side effect stays with the caller, who unequips the piece at
 * zero (combat.cpp:155-156, :441-442 @ f4bec41;
 * globalcontroller.lua:29-32 @ f4bec41), as with WearRules.
 *
 * <p>Spell damage never wears armor upstream (@ f4bec41), so this
 * class deliberately has no spell entry point and callers must
 * not route spell application here. The only wear path is the Lua
 * combat handler: {@code applyArmor} runs solely from the local
 * {@code onHit} when the hit succeeded and carries health damage
 * (combat/local.lua:178-206,267-281 @ f4bec41), fed by
 * {@code LuaManager::onHit} (luamanagerimp.cpp:585-626 @ f4bec41)
 * whose C++ callers are melee (npc.cpp:707-708, creature.cpp:
 * 349-350 @ f4bec41) and ranged (combat.cpp:246,305-306
 * @ f4bec41) — no caller sends it as magical damage. A harmful
 * magic effect instead notifies the victim with an empty damage
 * map straight into the class handler (spelleffects.cpp:365-368
 * @ f4bec41; npc.cpp:769-798 @ f4bec41), bypassing the Lua armor
 * handler entirely, and its health damage lands directly after
 * resistance scaling (spelleffects.cpp:369-389,687-712 @ f4bec41;
 * drain/absorb/sun variants spelleffects.cpp:750-776,862-874
 * @ f4bec41). {@code adjustDamageForArmor} has no other caller
 * (combat/local.lua:181 @ f4bec41). An enchanted weapon's physical
 * component still wears through the melee/ranged strike paths
 * above; only its magic component does not. There is therefore
 * no pre/post-armor pair for a spell to fold resistances into:
 * for physical hits the caller passes the already-resisted
 * damage as {@code damageBeforeArmor}, as the strike sites do.</p>
 */
public final class GearWearRules {
    /**
     * One armor-wear application. {@code slot} is the rolled slot
     * (see {@link CombatRules#pickRandomArmorSlot}); {@code unit}
     * is the worn armor unit in that slot, or null when the slot
     * holds no armor piece (the wear is spent on empty air, as
     * upstream). {@code result} is the WearRules outcome for the
     * piece, unchanged when no piece took the hit.
     */
    public record ArmorWearOutcome(int slot, ItemUnit unit, WearRules.Result result) {
    }

    private GearWearRules() {
    }

    /**
     * OpenMW combat/local.lua:190-193 @ f4bec41 (applyArmor): an
     * unarmed creature attacker (no weapon, no ammo) does not wear
     * the victim's armor, unless the
     * unarmedCreatureAttacksDamageArmor setting says otherwise
     * (common.lua:35 @ f4bec41, default false; no Java settings
     * surface carries it, so the default stands). The armor damage
     * reduction itself still applies upstream; only the condition
     * loss is exempt. Unarmed people and armed creatures wear
     * armor normally.
     */
    public static boolean armorWearApplies(boolean attackerCreature, boolean attackerHasWeapon,
                                           boolean attackerHasAmmo) {
        return !(attackerCreature && !attackerHasWeapon && !attackerHasAmmo);
    }

    /**
     * OpenMW combat/local.lua:178-193 @ f4bec41 (applyArmor) over
     * worn units: the roll picks one weighted slot (the shield
     * slot included on unblocked hits), and the picked piece takes
     * floor(after - before) condition through {@link WearRules},
     * clamped to [0, record maximum]. Shield hits are not
     * redistributed when no shield is worn (common.lua:36
     * @ f4bec41, default false), so a 90+ roll against a
     * shieldless victim wears nothing. A missing or non-armor
     * piece in the picked slot leaves every unit untouched.
     */
    public static ArmorWearOutcome applyArmorWear(Map<Integer, ItemUnit> armorBySlot, int roll0to99,
                                                  boolean hasShield, double damageBeforeArmor,
                                                  double damageAfterArmor) {
        int slot = CombatRules.pickRandomArmorSlot(roll0to99, false, hasShield);
        ItemUnit unit = armorBySlot == null ? null : armorBySlot.get(slot);
        if (unit == null || unit.obj == null || !"ARMO".equals(unit.obj.rec)) {
            return new ArmorWearOutcome(slot, null,
                WearRules.armorWear(null, damageBeforeArmor, damageAfterArmor));
        }
        return new ArmorWearOutcome(slot, unit,
            WearRules.applyArmorWear(unit, damageBeforeArmor, damageAfterArmor));
    }
}
