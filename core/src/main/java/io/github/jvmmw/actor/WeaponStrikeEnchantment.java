package io.github.jvmmw.actor;

import io.github.jvmmw.esm.EsmEffect;
import io.github.jvmmw.esm.EsmEnchantment;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.MagicRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure when-strikes resolution for one struck blow: given the
 * attacker's worn weapon record and its enchantment, the effect
 * lines that land on the victim and the lines that land back on
 * the attacker. No live instances are touched here and no charge
 * is spent here; the caller still pays the charge window and
 * hands the lines to the same filtered delivery the player path
 * uses, so magnitude and resistance rolls see identical inputs.
 *
 * <p>Only a WhenStrikes enchantment on an enchanted weapon fires:
 * cast-on-use, cast-once, and constant enchantments never land on
 * a strike. Melee splits by range, self lines to the attacker and
 * every other line to the victim. A projectile sends its self
 * lines to the victim as well, matching the upstream item cast,
 * where a thrown or ammunition record inflicts its self range on
 * the target instead of the caster. Charge stays with the caller:
 * melee blows pay through the cast window and projectiles fire
 * free, exactly as the existing strike sites already spend.</p>
 */
public final class WeaponStrikeEnchantment {
    private WeaponStrikeEnchantment() {
    }

    /** The strike outcome: whether the enchantment fires, and where each line lands. */
    public static final class Resolution {
        /** True when the weapon carries a WhenStrikes enchantment. */
        public final boolean fires;
        /** Lines landing on the victim, in enchantment file order. */
        public final List<EsmEffect> victimLines;
        /** Lines landing on the attacker, in enchantment file order. */
        public final List<EsmEffect> selfLines;

        public Resolution(boolean fires, List<EsmEffect> victimLines, List<EsmEffect> selfLines) {
            this.fires = fires;
            this.victimLines = victimLines == null ? List.of() : List.copyOf(victimLines);
            this.selfLines = selfLines == null ? List.of() : List.copyOf(selfLines);
        }
    }

    private static final Resolution NO_FIRE = new Resolution(false, List.of(), List.of());

    /** True when this weapon and enchantment land effects on a strike. */
    public static boolean firesOnStrike(EsmObject weapon, EsmEnchantment enchantment) {
        return weapon != null && weapon.enchantId != null && !weapon.enchantId.isEmpty()
            && enchantment != null && enchantment.type == EsmEnchantment.WHEN_STRIKES;
    }

    /** Melee resolution of one worn weapon. */
    public static Resolution resolve(EsmObject weapon, EsmEnchantment enchantment) {
        return resolve(weapon, enchantment, false);
    }

    /**
     * Strike resolution of one worn weapon. A projectile blow also
     * sends the self-range lines to the victim; a melee blow keeps
     * them on the attacker.
     */
    public static Resolution resolve(EsmObject weapon, EsmEnchantment enchantment, boolean fromProjectile) {
        if (!firesOnStrike(weapon, enchantment)) {
            return NO_FIRE;
        }
        List<EsmEffect> victim = new ArrayList<>();
        List<EsmEffect> self = new ArrayList<>();
        if (enchantment.effects != null) {
            for (EsmEffect line : enchantment.effects) {
                if (line == null) {
                    continue;
                }
                if (line.range == MagicRules.EFFECT_RANGE_SELF && !fromProjectile) {
                    self.add(line);
                } else {
                    victim.add(line);
                }
            }
        }
        return new Resolution(true, victim, self);
    }

    /** Melee resolution looking the enchantment up by the weapon record. */
    public static Resolution resolve(EsmObject weapon, Map<String, EsmEnchantment> enchantsById) {
        return resolve(weapon, enchantsById, false);
    }

    /** Strike resolution looking the enchantment up by the weapon record. */
    public static Resolution resolve(EsmObject weapon, Map<String, EsmEnchantment> enchantsById,
                                     boolean fromProjectile) {
        if (weapon == null || weapon.enchantId == null || weapon.enchantId.isEmpty()
            || enchantsById == null) {
            return NO_FIRE;
        }
        EsmEnchantment enchantment = enchantsById.get(weapon.enchantId.toLowerCase(Locale.ROOT));
        return resolve(weapon, enchantment, fromProjectile);
    }
}
