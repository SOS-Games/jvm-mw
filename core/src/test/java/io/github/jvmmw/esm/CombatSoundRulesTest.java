package io.github.jvmmw.esm;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Combat sound resolution against the upstream rules (@ f4bec41):
 * the fixed Weapon Swish and its Ranged exclusion
 * (character.cpp:1249-1268, 3034-3053), the silent landed weapon
 * hit, hand-to-hand hit ids (combat.cpp:510-523), shield-class
 * block ids (combat.cpp:141-148), the critical damage id
 * (npc.cpp:683-687), and the creature SOUND_GEN tiers
 * (loadsndg.hpp:26-36, creature.cpp:621-676, 710-750). Prefix
 * randomness is pinned by membership over seeded rolls, never by
 * one exact roll.
 */
class CombatSoundRulesTest {

    private static EsmObject weapon(int weaponType) {
        EsmObject obj = new EsmObject();
        obj.rec = "WEAP";
        obj.id = "test weapon";
        obj.weaponType = weaponType;
        return obj;
    }

    private static EsmObject shield(double weight) {
        EsmObject obj = new EsmObject();
        obj.rec = "ARMO";
        obj.id = "test shield";
        obj.armorType = EsmObject.ARMO_SHIELD;
        obj.weight = (float) weight;
        return obj;
    }

    private static Map<String, EsmSound> sounds(String... ids) {
        Map<String, EsmSound> map = new LinkedHashMap<>();
        for (String id : ids) {
            EsmSound sound = new EsmSound();
            sound.id = id;
            sound.sound = "fx/test.wav";
            map.put(id.toLowerCase(java.util.Locale.ROOT), sound);
        }
        return map;
    }

    private static String resolve(EsmObject weapon, CombatSoundRules.Kind kind, boolean bareHands,
                                  boolean werewolf, boolean healthDamage, EsmObject shield,
                                  Map<String, EsmSound> sounds, long seed) {
        return CombatSoundRules.resolve(weapon, kind, bareHands, werewolf, healthDamage, shield,
            sounds, new Random(seed));
    }

    @Test
    void meleeSwingAndMissResolveWeaponSwish() {
        // character.cpp:1267 plays the swish inside prepareHit, before
        // the hit outcome, so a miss whooshes exactly like a swing.
        EsmObject sword = weapon(1);
        assertEquals("Weapon Swish", resolve(sword, CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 1L));
        assertEquals("Weapon Swish", resolve(sword, CombatSoundRules.Kind.MISS,
            false, false, false, null, Map.of(), 2L));
        // Bare fists swing too (HandToHand is not Ranged).
        assertEquals("Weapon Swish", resolve(null, CombatSoundRules.Kind.SWING,
            true, false, false, null, Map.of(), 3L));
        // Unknown weapon types fall back to the melee class upstream.
        assertEquals("Weapon Swish", resolve(weapon(99), CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 4L));
    }

    @Test
    void thrownSwingsButRangedAndAmmoDoNot() {
        // character.cpp:1259-1268: only the Ranged class skips the swish.
        assertEquals("Weapon Swish", resolve(weapon(11), CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 5L));
        assertEquals("", resolve(weapon(9), CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 6L));
        assertEquals("", resolve(weapon(10), CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 7L));
        assertEquals("", resolve(weapon(12), CombatSoundRules.Kind.SWING,
            false, false, false, null, Map.of(), 8L));
    }

    @Test
    void werewolfSwingPrefersWolfSwingPrefixElseWeaponSwish() {
        // character.cpp:3046-3048: the WolfSwing prefix search only
        // overrides the default when it finds a record.
        Map<String, EsmSound> wolf = sounds("WolfSwing 1", "WolfSwing 2", "Weapon Swish");
        for (long seed = 0; seed < 20; seed++) {
            String id = resolve(weapon(0), CombatSoundRules.Kind.SWING,
                false, true, false, null, wolf, seed);
            assertTrue(id.equals("WolfSwing 1") || id.equals("WolfSwing 2"), id);
        }
        assertEquals("Weapon Swish", resolve(weapon(0), CombatSoundRules.Kind.SWING,
            false, true, false, null, sounds("Weapon Swish"), 9L));
        assertEquals("Weapon Swish", resolve(weapon(0), CombatSoundRules.Kind.SWING,
            false, true, false, null, null, 10L));
    }

    @Test
    void swingVolumeAndPitchFollowAttackStrength() {
        // character.cpp:3038-3039: volume 0.98 + 0.02x, pitch 0.75 + 0.4x.
        assertEquals(0.98f, CombatSoundRules.swingVolume(0.0), 1e-6);
        assertEquals(1.0f, CombatSoundRules.swingVolume(1.0), 1e-6);
        assertEquals(0.99f, CombatSoundRules.swingVolume(0.5), 1e-6);
        assertEquals(0.75f, CombatSoundRules.swingPitch(0.0), 1e-6);
        assertEquals(1.15f, CombatSoundRules.swingPitch(1.0), 1e-6);
        assertEquals(0.95f, CombatSoundRules.swingPitch(0.5), 1e-6);
        assertEquals(1.0f, CombatSoundRules.swingVolume(4.0), 1e-6);
    }

    @Test
    void landedWeaponHitIsSilentUpstream() {
        // npc.cpp:605-709 and combat.cpp:224-308 play no generic
        // weapon-hit sound; only the special cases below do.
        assertEquals("", resolve(weapon(1), CombatSoundRules.Kind.HIT,
            false, false, false, null, Map.of(), 11L));
        assertEquals("", resolve(weapon(9), CombatSoundRules.Kind.HIT,
            false, false, false, null, Map.of(), 12L));
    }

    @Test
    void bareHandHitResolvesHandToHandIdsUnlessVictimHelpless() {
        // combat.cpp:518-523: two literal ids at random, skipped when
        // the hit deals health damage to a paralyzed or down victim.
        for (long seed = 0; seed < 20; seed++) {
            String id = resolve(null, CombatSoundRules.Kind.HIT,
                true, false, false, null, Map.of(), seed);
            assertTrue(id.equals("Hand To Hand Hit") || id.equals("Hand To Hand Hit 2"), id);
        }
        assertEquals("", resolve(null, CombatSoundRules.Kind.HIT,
            true, false, true, null, Map.of(), 13L));
        // Creature natural attacks never take the hand-to-hand branch.
        assertEquals("", resolve(null, CombatSoundRules.Kind.HIT,
            false, false, false, null, Map.of(), 14L));
    }

    @Test
    void werewolfBareHandHitUsesWolfHitPrefixOrNothing() {
        // combat.cpp:512-517: prefix search only, no fallback ids.
        Map<String, EsmSound> wolf = sounds("WolfHitA", "WolfHitB");
        for (long seed = 0; seed < 20; seed++) {
            String id = resolve(null, CombatSoundRules.Kind.HIT,
                true, true, false, null, wolf, seed);
            assertTrue(id.equals("WolfHitA") || id.equals("WolfHitB"), id);
        }
        assertEquals("", resolve(null, CombatSoundRules.Kind.HIT,
            true, true, false, null, Map.of(), 15L));
    }

    @Test
    void blockResolvesByShieldArmorClass() {
        // combat.cpp:142-148: the shield equipment skill picks the
        // id; shield type weight class is 15 (SkillRules), so 5 is
        // light, 10 medium, 20 heavy.
        assertEquals("Light Armor Hit", resolve(weapon(1), CombatSoundRules.Kind.BLOCK,
            false, false, false, shield(5), Map.of(), 16L));
        assertEquals("Medium Armor Hit", resolve(weapon(1), CombatSoundRules.Kind.BLOCK,
            false, false, false, shield(10), Map.of(), 17L));
        assertEquals("Heavy Armor Hit", resolve(weapon(1), CombatSoundRules.Kind.BLOCK,
            false, false, false, shield(20), Map.of(), 18L));
        // No else upstream: missing shield or non-armor piece is silent.
        assertEquals("", resolve(weapon(1), CombatSoundRules.Kind.BLOCK,
            false, false, false, null, Map.of(), 19L));
        assertEquals("", resolve(weapon(1), CombatSoundRules.Kind.BLOCK,
            false, false, false, weapon(1), Map.of(), 20L));
    }

    @Test
    void criticalResolvesOnlyWithHealthDamage() {
        // npc.cpp:683-687: unaware landed hit with health damage.
        assertEquals("critical damage", resolve(weapon(1), CombatSoundRules.Kind.CRITICAL,
            false, false, true, null, Map.of(), 21L));
        assertEquals("", resolve(weapon(1), CombatSoundRules.Kind.CRITICAL,
            false, false, false, null, Map.of(), 22L));
    }

    @Test
    void nullAndUnknownInputsAreSafe() {
        assertEquals("", CombatSoundRules.resolve(weapon(1), null,
            false, false, false, null, Map.of(), new Random(23L)));
        assertEquals("Weapon Swish", CombatSoundRules.swingSound(-3, false, null, null));
        assertEquals("Hand To Hand Hit", CombatSoundRules.handHitSound(false, false, null, null));
        assertEquals("", CombatSoundRules.blockSound(null));
        assertEquals(-1, CombatSoundRules.sndgTypeForName(null, false, false, true));
        assertEquals("", CombatSoundRules.resolveSoundGen(null, "rat", null, 4, null));
        assertEquals(0.98f, CombatSoundRules.swingVolume(Double.NaN), 1e-6);
    }

    @Test
    void sndgTypeForNameMapsCreatureNames() {
        // creature.cpp:710-750: feet need ground, swim underwater,
        // flying never resolves; vocals map directly.
        assertEquals(0, CombatSoundRules.sndgTypeForName("left", false, false, true));
        assertEquals(1, CombatSoundRules.sndgTypeForName("right", false, false, true));
        assertEquals(2, CombatSoundRules.sndgTypeForName("left", false, true, false));
        assertEquals(3, CombatSoundRules.sndgTypeForName("right", false, true, false));
        assertEquals(-1, CombatSoundRules.sndgTypeForName("left", true, false, true));
        assertEquals(-1, CombatSoundRules.sndgTypeForName("left", false, false, false));
        assertEquals(2, CombatSoundRules.sndgTypeForName("swimleft", true, false, false));
        assertEquals(3, CombatSoundRules.sndgTypeForName("swimright", false, false, false));
        assertEquals(4, CombatSoundRules.sndgTypeForName("moan", false, false, false));
        assertEquals(5, CombatSoundRules.sndgTypeForName("roar", false, false, false));
        assertEquals(6, CombatSoundRules.sndgTypeForName("scream", false, false, false));
        assertEquals(7, CombatSoundRules.sndgTypeForName("land", false, false, false));
        assertEquals(-1, CombatSoundRules.sndgTypeForName("bogus", false, false, true));
    }

    private static CombatSoundRules.SoundGen row(String creature, int type, String sound) {
        return new CombatSoundRules.SoundGen("row " + creature + " " + type, creature, type, sound);
    }

    @Test
    void soundGenTiersExactThenModelThenFallback() {
        // creature.cpp:638-675: own creature rows, then same-model
        // creature rows, then creature-less rows, random in tier.
        List<CombatSoundRules.SoundGen> gens = List.of(
            row("rat", CombatSoundRules.SNDG_MOAN, "rat moan"),
            row("rat", CombatSoundRules.SNDG_MOAN, "rat moan 2"),
            row("guar", CombatSoundRules.SNDG_MOAN, "guar moan"),
            row("", CombatSoundRules.SNDG_MOAN, "any moan"),
            row(null, CombatSoundRules.SNDG_ROAR, "any roar"),
            row("bat", CombatSoundRules.SNDG_ROAR, "bat roar"));
        for (long seed = 0; seed < 20; seed++) {
            String own = CombatSoundRules.resolveSoundGen(gens, "Rat", "guar",
                CombatSoundRules.SNDG_MOAN, new Random(seed));
            assertTrue(own.equals("rat moan") || own.equals("rat moan 2"), own);
            String model = CombatSoundRules.resolveSoundGen(gens, "wolf",
                "guar", CombatSoundRules.SNDG_MOAN, new Random(seed));
            assertEquals("guar moan", model);
            String fallback = CombatSoundRules.resolveSoundGen(gens, "wolf", "guar",
                CombatSoundRules.SNDG_ROAR, new Random(seed));
            assertEquals("any roar", fallback);
        }
    }

    @Test
    void soundGenWithoutRowsOrBadTypeResolvesNone() {
        List<CombatSoundRules.SoundGen> gens = List.of(row("rat", CombatSoundRules.SNDG_MOAN, "rat moan"));
        assertEquals("", CombatSoundRules.resolveSoundGen(gens, "wolf", null,
            CombatSoundRules.SNDG_SCREAM, new Random(24L)));
        assertEquals("", CombatSoundRules.resolveSoundGen(gens, "rat", null, -1, new Random(25L)));
        assertEquals("", CombatSoundRules.resolveSoundGen(gens, "rat", null, 8, new Random(26L)));
        assertEquals("", CombatSoundRules.resolveSoundGen(List.of(), "rat", null, 4, new Random(27L)));
        // A winning tier with an empty sound stays empty upstream
        // (creature.cpp:670-671 returns the pick as-is).
        List<CombatSoundRules.SoundGen> emptySound = List.of(
            row("rat", CombatSoundRules.SNDG_MOAN, ""),
            row("", CombatSoundRules.SNDG_MOAN, "any moan"));
        assertEquals("", CombatSoundRules.resolveSoundGen(emptySound, "rat", null,
            CombatSoundRules.SNDG_MOAN, new Random(28L)));
    }

    private static EsmMagicEffect mgef(int index, int school) {
        EsmMagicEffect mgef = new EsmMagicEffect();
        mgef.index = index;
        mgef.id = "E" + index;
        mgef.school = school;
        return mgef;
    }

    private static EsmEnchantment enchantmentWithEffects(int... effectIds) {
        EsmEnchantment enchantment = new EsmEnchantment();
        enchantment.type = EsmEnchantment.WHEN_USED;
        for (int effectId : effectIds) {
            enchantment.effects.add(new EsmEffect(effectId, -1, -1, 0, 0, 1, 1, 1));
        }
        return enchantment;
    }

    private static final String[] FAILURE_BY_SCHOOL = {
        "Alteration Fail", "Conjuration Fail", "Destruction Fail",
        "Illusion Fail", "Mysticism Fail", "Restoration Fail",
    };

    // spellcasting.cpp:320-330 @ f4bec41: the refusal plays the
    // failure sound of the first effect's school.
    @Test
    void insufficientChargeSoundUsesFirstEffectSchool() {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[14] = mgef(14, 2);
        byIndex[15] = mgef(15, 3);
        EsmEnchantment enchantment = enchantmentWithEffects(14, 15);
        assertEquals(2, CombatSoundRules.schoolForInsufficientCharge(enchantment, byIndex));
        assertEquals("Destruction Fail",
            CombatSoundRules.insufficientChargeSound(enchantment, byIndex, FAILURE_BY_SCHOOL));
    }

    // spellcasting.cpp:320 @ f4bec41: no effect lines keep the
    // Alteration default; an unknown effect id resolves there too.
    @Test
    void insufficientChargeSoundDefaultsAlteration() {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[14] = mgef(14, 5);
        assertEquals(CombatSoundRules.SCHOOL_ALTERATION,
            CombatSoundRules.schoolForInsufficientCharge(enchantmentWithEffects(), byIndex));
        assertEquals("Alteration Fail", CombatSoundRules.insufficientChargeSound(
            enchantmentWithEffects(), byIndex, FAILURE_BY_SCHOOL));
        assertEquals("Alteration Fail", CombatSoundRules.insufficientChargeSound(
            null, byIndex, FAILURE_BY_SCHOOL));
        assertEquals("Alteration Fail", CombatSoundRules.insufficientChargeSound(
            enchantmentWithEffects(99), byIndex, FAILURE_BY_SCHOOL));
        assertEquals("Alteration Fail", CombatSoundRules.insufficientChargeSound(
            enchantmentWithEffects(14), null, FAILURE_BY_SCHOOL));
    }

    @Test
    void insufficientChargeSoundEmptyWithoutEntry() {
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[14] = mgef(14, 2);
        EsmEnchantment enchantment = enchantmentWithEffects(14);
        assertEquals("", CombatSoundRules.insufficientChargeSound(enchantment, byIndex, null));
        assertEquals("", CombatSoundRules.insufficientChargeSound(enchantment, byIndex,
            new String[] {"Alteration Fail"}));
        assertEquals("", CombatSoundRules.insufficientChargeSound(enchantment, byIndex,
            new String[] {"Alteration Fail", "Conjuration Fail", null}));
        assertEquals("", CombatSoundRules.insufficientChargeSound(enchantment, byIndex,
            new String[] {"Alteration Fail", "Conjuration Fail", ""}));
    }

    // store.cpp:889-894, 923-927 @ f4bec41: upstream synthesizes
    // "Spell Failure " + lowercase school id per MagicSchool; no
    // SKIL subrecord carries these names. Order is MEDT
    // (loadskil.cpp:148-155): Alteration..Restoration.
    @Test
    void schoolFailureSoundsMatchUpstreamSynthesis() {
        assertEquals(6, CombatSoundRules.SCHOOL_COUNT);
        assertArrayEquals(new String[] {
            "Spell Failure alteration", "Spell Failure conjuration",
            "Spell Failure destruction", "Spell Failure illusion",
            "Spell Failure mysticism", "Spell Failure restoration",
        }, CombatSoundRules.schoolFailureSounds());
        assertEquals("Spell Failure alteration",
            CombatSoundRules.schoolFailureSound(CombatSoundRules.SCHOOL_ALTERATION));
        assertEquals("Spell Failure destruction",
            CombatSoundRules.schoolFailureSound(CombatSoundRules.SCHOOL_DESTRUCTION));
        assertEquals("Spell Failure restoration",
            CombatSoundRules.schoolFailureSound(CombatSoundRules.SCHOOL_RESTORATION));
        // Bounds: outside 0..5 resolves "" (MagicSchool lookup bounds).
        assertEquals("", CombatSoundRules.schoolFailureSound(-1));
        assertEquals("", CombatSoundRules.schoolFailureSound(6));
        assertEquals("", CombatSoundRules.schoolFailureSound(99));
        // Fresh array per call: caller mutation must not leak.
        String[] table = CombatSoundRules.schoolFailureSounds();
        table[0] = "bogus";
        assertEquals("Spell Failure alteration", CombatSoundRules.schoolFailureSounds()[0]);
    }

    @Test
    void insufficientChargeSoundAcceptsBuiltTable() {
        // spellcasting.cpp:320-330 @ f4bec41 with the synthesized table.
        EsmMagicEffect[] byIndex = new EsmMagicEffect[MagicRules.EFFECT_COUNT];
        byIndex[14] = mgef(14, 2);
        assertEquals("Spell Failure destruction",
            CombatSoundRules.insufficientChargeSound(enchantmentWithEffects(14), byIndex,
                CombatSoundRules.schoolFailureSounds()));
        assertEquals("Spell Failure alteration",
            CombatSoundRules.insufficientChargeSound(enchantmentWithEffects(), byIndex,
                CombatSoundRules.schoolFailureSounds()));
    }

    // weapontype.cpp:99-341 + loadweap.hpp:120-121 @ f4bec41: base
    // per weapon type plus " Up"/" Down"; weapon.cpp:123-135 reads
    // them by type. Axe and thrown types carry the Blunt base.
    @Test
    void weaponEquipSoundsFollowWeaponTypeTable() {
        assertEquals("Item Weapon Bow Up", CombatSoundRules.weaponEquipUpSound(9));
        assertEquals("Item Weapon Bow Down", CombatSoundRules.weaponEquipDownSound(9));
        assertEquals("Item Weapon Crossbow Up", CombatSoundRules.weaponEquipUpSound(10));
        assertEquals("Item Weapon Crossbow Down", CombatSoundRules.weaponEquipDownSound(10));
        assertEquals("Item Ammo Up", CombatSoundRules.weaponEquipUpSound(12));
        assertEquals("Item Ammo Down", CombatSoundRules.weaponEquipDownSound(13));
        assertEquals("Item Weapon Blunt Up", CombatSoundRules.weaponEquipUpSound(11));
        assertEquals("Item Weapon Blunt Up", CombatSoundRules.weaponEquipUpSound(7));
        assertEquals("Item Weapon Blunt Down", CombatSoundRules.weaponEquipDownSound(8));
        assertEquals("Item Weapon Longblade Up", CombatSoundRules.weaponEquipUpSound(1));
        assertEquals("Item Weapon Longblade Up", CombatSoundRules.weaponEquipUpSound(2));
        assertEquals("Item Weapon Spear Up", CombatSoundRules.weaponEquipUpSound(6));
        assertEquals("Item Weapon Shortblade Up", CombatSoundRules.weaponEquipUpSound(0));
        // Soundless pseudo types: PickProbe, HandToHand, Spell, None.
        for (int type : new int[] {-4, -3, -2, -1}) {
            assertEquals("", CombatSoundRules.weaponEquipUpSound(type), "type " + type);
            assertEquals("", CombatSoundRules.weaponEquipDownSound(type), "type " + type);
        }
        // Unknown types take the ShortBlade fallback (weapontype.cpp:419).
        assertEquals("Item Weapon Shortblade Up", CombatSoundRules.weaponEquipUpSound(99));
        assertEquals("Item Weapon Shortblade Down", CombatSoundRules.weaponEquipDownSound(-5));
        assertEquals("Item Weapon Bow", CombatSoundRules.ITEM_WEAPON_BOW);
        assertEquals("Item Weapon Crossbow", CombatSoundRules.ITEM_WEAPON_CROSSBOW);
        assertEquals("Item Ammo", CombatSoundRules.ITEM_AMMO);
    }

    // character.cpp:1017-1021 @ f4bec41: bowstring draw/loose are
    // NIF "sound:" text keys, not record fields; pinned unresolved.
    @Test
    void bowLooseSoundStaysUnresolved() {
        assertEquals("", CombatSoundRules.bowLooseSound(9));
        assertEquals("", CombatSoundRules.bowLooseSound(10));
        assertEquals("", CombatSoundRules.bowLooseSound(1));
    }

    // combat.cpp:224-308, 281-288 @ f4bec41: projectileHit plays
    // no generic hit sound; only the unaware-victim critical.
    @Test
    void projectileHitSoundOnlyCriticalOnUnaware() {
        assertEquals("critical damage", CombatSoundRules.projectileHitSound(true, true, false));
        assertEquals("", CombatSoundRules.projectileHitSound(true, false, false));
        assertEquals("", CombatSoundRules.projectileHitSound(true, true, true));
        assertEquals("", CombatSoundRules.projectileHitSound(false, true, false));
        assertEquals("", CombatSoundRules.projectileHitSound(false, false, false));
    }

    // character.cpp:1483-1491 @ f4bec41: after transforming with a
    // weapon type change (draw reset, mechanicsmanagerimp.cpp:
    // 1947-1948), a random WolfEquip* record plays once. Unarmed
    // transform, transform back, and same-form re-trigger (no type
    // change left) are silent; no record fails open to "".
    @Test
    void werewolfEquipSoundOnlyOnWerewolfWeaponTypeChange() {
        assertEquals("WolfEquip", CombatSoundRules.WOLF_EQUIP_PREFIX);
        Map<String, EsmSound> wolf = sounds("WolfEquip 1", "WolfEquip 2");
        for (long seed = 0; seed < 20; seed++) {
            String id = CombatSoundRules.werewolfEquipSound(true, true, wolf, new Random(seed));
            assertTrue(id.equals("WolfEquip 1") || id.equals("WolfEquip 2"), id);
        }
        // Single candidate resolves exactly, any seed, null rng included.
        Map<String, EsmSound> one = sounds("WolfEquipA");
        assertEquals("WolfEquipA", CombatSoundRules.werewolfEquipSound(true, true, one, new Random(31L)));
        assertEquals("WolfEquipA", CombatSoundRules.werewolfEquipSound(true, true, one, null));
        // Transform back off: silent even with a type change.
        assertEquals("", CombatSoundRules.werewolfEquipSound(false, true, wolf, new Random(32L)));
        // Already werewolf, no fresh type change: no re-trigger.
        assertEquals("", CombatSoundRules.werewolfEquipSound(true, false, wolf, new Random(33L)));
        // Unknown sound id data fails open to silence.
        assertEquals("", CombatSoundRules.werewolfEquipSound(true, true, Map.of(), new Random(34L)));
        assertEquals("", CombatSoundRules.werewolfEquipSound(true, true, null, new Random(35L)));
        assertEquals("", CombatSoundRules.werewolfEquipSound(true, true,
            sounds("Weapon Swish", "WolfSwing 1"), new Random(36L)));
    }

    // character.cpp:1506-1516 @ f4bec41: the fixed WolfRun id
    // loops positional while werewolf + running + not swimming +
    // weapon type None (-1); every other state resolves "" (stop).
    @Test
    void werewolfRunSoundLoopsOnlyRunningUnarmedDry() {
        assertEquals("WolfRun", CombatSoundRules.WOLF_RUN);
        assertEquals("WolfRun", CombatSoundRules.werewolfRunSound(true, true, false, -1));
        assertEquals("", CombatSoundRules.werewolfRunSound(false, true, false, -1));
        assertEquals("", CombatSoundRules.werewolfRunSound(true, false, false, -1));
        assertEquals("", CombatSoundRules.werewolfRunSound(true, true, true, -1));
        assertEquals("", CombatSoundRules.werewolfRunSound(true, true, false, -3));
        assertEquals("", CombatSoundRules.werewolfRunSound(true, true, false, 1));
        assertEquals("", CombatSoundRules.werewolfRunSound(true, true, false, 9));
    }
}
