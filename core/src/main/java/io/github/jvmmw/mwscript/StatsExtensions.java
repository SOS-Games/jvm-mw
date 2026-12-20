/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import io.github.jvmmw.actor.AttributeValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Stats opcodes (apps/openmw/mwscript/statsextensions.cpp:1423-1623 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:371-508 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:371-500 @ f4bec41.
 *
 * <p>Creature/NPC stats, spells, factions, world and window services with no Java source yet
 * sit behind {@link Callbacks} (default no-op/zero); wiring replaces that one install call.
 * Attribute, dynamic and skill indexes follow the opcodes.hpp:373-375 counts and the
 * extensions0.cpp:375-389 name tables. Magic-effect ids travel as their PascalCase RefId
 * strings (components/esm3/loadmgef.cpp:28-248 @ f4bec41).
 */
public final class StatsExtensions {

    // OpenMW components/compiler/opcodes.hpp:379-500 @ f4bec41
    public static final int OPCODE_GET_ATTRIBUTE = 0x2000027;
    public static final int OPCODE_GET_ATTRIBUTE_EXPLICIT = 0x200002f;
    public static final int OPCODE_SET_ATTRIBUTE = 0x2000037;
    public static final int OPCODE_SET_ATTRIBUTE_EXPLICIT = 0x200003f;
    public static final int OPCODE_MOD_ATTRIBUTE = 0x2000047;
    public static final int OPCODE_MOD_ATTRIBUTE_EXPLICIT = 0x200004f;
    public static final int OPCODE_GET_DYNAMIC = 0x2000057;
    public static final int OPCODE_GET_DYNAMIC_EXPLICIT = 0x200005a;
    public static final int OPCODE_SET_DYNAMIC = 0x200005d;
    public static final int OPCODE_SET_DYNAMIC_EXPLICIT = 0x2000060;
    public static final int OPCODE_MOD_DYNAMIC = 0x2000063;
    public static final int OPCODE_MOD_DYNAMIC_EXPLICIT = 0x2000066;
    public static final int OPCODE_MOD_CURRENT_DYNAMIC = 0x2000069;
    public static final int OPCODE_MOD_CURRENT_DYNAMIC_EXPLICIT = 0x200006c;
    public static final int OPCODE_GET_DYNAMIC_GET_RATIO = 0x200006f;
    public static final int OPCODE_GET_DYNAMIC_GET_RATIO_EXPLICIT = 0x2000072;
    public static final int OPCODE_GET_SKILL = 0x200008e;
    public static final int OPCODE_GET_SKILL_EXPLICIT = 0x20000a9;
    public static final int OPCODE_SET_SKILL = 0x20000c4;
    public static final int OPCODE_SET_SKILL_EXPLICIT = 0x20000df;
    public static final int OPCODE_MOD_SKILL = 0x20000fa;
    public static final int OPCODE_MOD_SKILL_EXPLICIT = 0x2000115;
    public static final int OPCODE_GET_MAGIC_EFFECT = 0x2000264;
    public static final int OPCODE_GET_MAGIC_EFFECT_EXPLICIT = 0x200027c;
    public static final int OPCODE_SET_MAGIC_EFFECT = 0x2000294;
    public static final int OPCODE_SET_MAGIC_EFFECT_EXPLICIT = 0x20002ac;
    public static final int OPCODE_MOD_MAGIC_EFFECT = 0x20002c4;
    public static final int OPCODE_MOD_MAGIC_EFFECT_EXPLICIT = 0x20002dc;
    public static final int OPCODE_GET_PC_CRIME_LEVEL = 0x20001ec;
    public static final int OPCODE_SET_PC_CRIME_LEVEL = 0x20001ed;
    public static final int OPCODE_MOD_PC_CRIME_LEVEL = 0x20001ee;
    public static final int OPCODE_ADD_SPELL = 0x2000147;
    public static final int OPCODE_ADD_SPELL_EXPLICIT = 0x2000148;
    public static final int OPCODE_REMOVE_SPELL = 0x2000149;
    public static final int OPCODE_REMOVE_SPELL_EXPLICIT = 0x200014a;
    public static final int OPCODE_GET_SPELL = 0x200014b;
    public static final int OPCODE_GET_SPELL_EXPLICIT = 0x200014c;
    public static final int OPCODE_PC_RAISE_RANK = 0x2000b;
    public static final int OPCODE_PC_LOWER_RANK = 0x2000c;
    public static final int OPCODE_PC_JOIN_FACTION = 0x2000d;
    public static final int OPCODE_PC_RAISE_RANK_EXPLICIT = 0x20029;
    public static final int OPCODE_PC_LOWER_RANK_EXPLICIT = 0x2002a;
    public static final int OPCODE_PC_JOIN_FACTION_EXPLICIT = 0x2002b;
    public static final int OPCODE_GET_PC_RANK = 0x2000e;
    public static final int OPCODE_GET_PC_RANK_EXPLICIT = 0x2000f;
    public static final int OPCODE_MOD_DISPOSITION = 0x200014d;
    public static final int OPCODE_MOD_DISPOSITION_EXPLICIT = 0x200014e;
    public static final int OPCODE_SET_DISPOSITION = 0x20001a4;
    public static final int OPCODE_SET_DISPOSITION_EXPLICIT = 0x20001a5;
    public static final int OPCODE_GET_DISPOSITION = 0x20001a6;
    public static final int OPCODE_GET_DISPOSITION_EXPLICIT = 0x20001a7;
    public static final int OPCODE_GET_LEVEL = 0x200018c;
    public static final int OPCODE_GET_LEVEL_EXPLICIT = 0x200018d;
    public static final int OPCODE_SET_LEVEL = 0x200018e;
    public static final int OPCODE_SET_LEVEL_EXPLICIT = 0x200018f;
    public static final int OPCODE_GET_DEAD_COUNT = 0x20001a3;
    public static final int OPCODE_GET_PC_FAC_REP = 0x20012;
    public static final int OPCODE_GET_PC_FAC_REP_EXPLICIT = 0x20013;
    public static final int OPCODE_SET_PC_FAC_REP = 0x20014;
    public static final int OPCODE_SET_PC_FAC_REP_EXPLICIT = 0x20015;
    public static final int OPCODE_MOD_PC_FAC_REP = 0x20016;
    public static final int OPCODE_MOD_PC_FAC_REP_EXPLICIT = 0x20017;
    public static final int OPCODE_GET_COMMON_DISEASE = 0x20001a8;
    public static final int OPCODE_GET_COMMON_DISEASE_EXPLICIT = 0x20001a9;
    public static final int OPCODE_GET_BLIGHT_DISEASE = 0x20001aa;
    public static final int OPCODE_GET_BLIGHT_DISEASE_EXPLICIT = 0x20001ab;
    public static final int OPCODE_GET_RACE = 0x20001d9;
    public static final int OPCODE_GET_RACE_EXPLICIT = 0x20001da;
    public static final int OPCODE_PC_EXPELLED = 0x20018;
    public static final int OPCODE_PC_EXPELLED_EXPLICIT = 0x20019;
    public static final int OPCODE_PC_EXPELL = 0x2001a;
    public static final int OPCODE_PC_EXPELL_EXPLICIT = 0x2001b;
    public static final int OPCODE_PC_CLEAR_EXPELLED = 0x2001c;
    public static final int OPCODE_PC_CLEAR_EXPELLED_EXPLICIT = 0x2001d;
    public static final int OPCODE_RAISE_RANK = 0x20001e8;
    public static final int OPCODE_RAISE_RANK_EXPLICIT = 0x20001e9;
    public static final int OPCODE_LOWER_RANK = 0x20001ea;
    public static final int OPCODE_LOWER_RANK_EXPLICIT = 0x20001eb;
    public static final int OPCODE_ON_DEATH = 0x20001fc;
    public static final int OPCODE_ON_DEATH_EXPLICIT = 0x2000205;
    public static final int OPCODE_ON_MURDER = 0x2000249;
    public static final int OPCODE_ON_MURDER_EXPLICIT = 0x200024a;
    public static final int OPCODE_ON_KNOCKOUT = 0x2000240;
    public static final int OPCODE_ON_KNOCKOUT_EXPLICIT = 0x2000241;
    public static final int OPCODE_BECOME_WEREWOLF = 0x2000217;
    public static final int OPCODE_BECOME_WEREWOLF_EXPLICIT = 0x2000218;
    public static final int OPCODE_UNDO_WEREWOLF = 0x2000219;
    public static final int OPCODE_UNDO_WEREWOLF_EXPLICIT = 0x200021a;
    public static final int OPCODE_SET_WEREWOLF_ACROBATICS = 0x200021b;
    public static final int OPCODE_SET_WEREWOLF_ACROBATICS_EXPLICIT = 0x200021c;
    public static final int OPCODE_IS_WEREWOLF = 0x20001fd;
    public static final int OPCODE_IS_WEREWOLF_EXPLICIT = 0x20001fe;
    public static final int OPCODE_GET_WEREWOLF_KILLS = 0x20001e2;
    public static final int OPCODE_REMOVE_SPELL_EFFECTS = 0x200022b;
    public static final int OPCODE_REMOVE_SPELL_EFFECTS_EXPLICIT = 0x200022c;
    public static final int OPCODE_REMOVE_EFFECTS = 0x200022d;
    public static final int OPCODE_REMOVE_EFFECTS_EXPLICIT = 0x200022e;
    public static final int OPCODE_RESURRECT = 0x200022f;
    public static final int OPCODE_RESURRECT_EXPLICIT = 0x2000230;
    public static final int OPCODE_GET_STAT = 0x200024e;
    public static final int OPCODE_GET_STAT_EXPLICIT = 0x200024f;
    public static final int OPCODE_GET_PC_VISION_BONUS = 0x2000322;
    public static final int OPCODE_SET_PC_VISION_BONUS = 0x2000323;
    public static final int OPCODE_MOD_PC_VISION_BONUS = 0x2000324;

    // OpenMW components/esm3/loadspel.hpp:23-31 @ f4bec41 (SpellType)
    public static final int ST_SPELL = 0;
    public static final int ST_ABILITY = 1;
    public static final int ST_BLIGHT = 2;
    public static final int ST_DISEASE = 3;
    public static final int ST_CURSE = 4;
    public static final int ST_POWER = 5;

    /**
     * DynamicStat float pool (apps/openmw/mwmechanics/stat.hpp:49-78, stat.cpp:43-104 @ f4bec41).
     * mModifier here is the Stat modifier (modified minus base), as in C++ Stat::mModifier.
     */
    public static final class DynamicStat {
        private float base;
        private float modifier;
        private float current;

        public DynamicStat() {
            this(0f, 0f, 0f);
        }

        public DynamicStat(float base, float modified, float current) {
            this.base = base;
            this.modifier = modified;
            this.current = current;
        }

        public DynamicStat(float base) {
            this(base, 0f, base);
        }

        public DynamicStat(DynamicStat other) {
            this(other.base, other.modifier, other.current);
        }

        // OpenMW apps/openmw/mwmechanics/stat.cpp:22-28 @ f4bec41
        public float getModified(boolean capped) {
            if (capped) {
                return Math.max(0f, modifier + base);
            }
            return modifier + base;
        }

        public float getModified() {
            return getModified(true);
        }

        // OpenMW apps/openmw/mwmechanics/stat.cpp:69-91 @ f4bec41
        public void setCurrent(float value, boolean allowDecreaseBelowZero, boolean allowIncreaseAboveModified) {
            if (value > current) {
                if (value <= getModified() || allowIncreaseAboveModified) {
                    current = value;
                } else if (current > getModified()) {
                    return;
                } else {
                    current = getModified();
                }
            } else if (value > 0 || allowDecreaseBelowZero) {
                current = value;
            } else if (current > 0) {
                current = 0;
            }
        }

        public void setCurrent(float value, boolean allowDecreaseBelowZero) {
            setCurrent(value, allowDecreaseBelowZero, false);
        }

        // OpenMW apps/openmw/mwmechanics/stat.cpp:93-104 @ f4bec41
        public float getRatio(boolean nanIsZero) {
            float modified = getModified();
            if (modified == 0f) {
                if (nanIsZero) {
                    return modified;
                }
                return 1f;
            }
            return current / modified;
        }

        public float getBase() {
            return base;
        }

        public void setBase(float value) {
            base = value;
        }

        public float getModifier() {
            return modifier;
        }

        public void setModifier(float value) {
            modifier = value;
        }

        public float getCurrent() {
            return current;
        }

        public void setCurrentValue(float value) {
            current = value;
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:45-65 @ f4bec41
    public static void modStat(AttributeValue stat, float amount) {
        float base = stat.getBase();
        float modifier = stat.getModifier() - stat.getDamage();
        float modified = base + modifier;
        if ((modifier <= 0.f || base >= 100.f) && amount > 0.f) {
            amount = Math.max(0.f, Math.min(amount, 100.f - modified));
        }
        float newModified = modified + amount;
        if (newModified < 0.f) {
            if (modified >= 0.f) {
                newModified = 0.f;
            } else if (newModified < modified) {
                newModified = modified;
            }
        }
        stat.setBase(Math.max(0.f, Math.min(100.f, base + amount)), true);
        stat.setModifier(newModified - stat.getBase());
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:36-43 @ f4bec41
    private static String getDialogueActorFaction(String actor, Callbacks callbacks) {
        String factionId = callbacks.getPrimaryFaction(actor);
        if (factionId == null || factionId.isEmpty()) {
            throw new RuntimeException("failed to determine dialogue actors faction (because actor is factionless)");
        }
        return factionId;
    }

    /** Creature/NPC stats services (no Java source yet). Ids are RefId strings; indexes per class javadoc. */
    public interface Callbacks {
        default String getPlayerId() {
            return "player";
        }

        default boolean isActor(String id) {
            return false;
        }

        default boolean isNpc(String id) {
            return false;
        }

        default boolean isPlayer(String id) {
            return false;
        }

        // statsextensions.cpp:80-110,393: CreatureStats level / Class::getSkill (modified skill value).
        default int getLevel(String id) {
            return -1;
        }

        default void setLevel(String id, int value) {
        }

        default float getSkill(String id, int skillIndex) {
            return 0f;
        }

        // statsextensions.cpp:127-186,420-449: attribute/skill pools travel as copies (C++ by-value locals).
        default AttributeValue getAttribute(String id, int index) {
            return new AttributeValue();
        }

        default void setAttribute(String id, int index, AttributeValue value) {
        }

        default AttributeValue getSkillValue(String id, int skillIndex) {
            return new AttributeValue();
        }

        default void setSkillValue(String id, int skillIndex, AttributeValue value) {
        }

        default void setSkillBase(String id, int skillIndex, float value) {
        }

        // statsextensions.cpp:205-215,242-247,290-341,368: dynamic pools travel as copies.
        default boolean hasItemHealth(String id) {
            return false;
        }

        default float getItemMaxHealth(String id) {
            return 0f;
        }

        default DynamicStat getDynamic(String id, int index) {
            return new DynamicStat();
        }

        default void setDynamic(String id, int index, DynamicStat stat) {
        }

        default void setKnockedDown(String id, boolean value) {
        }

        // statsextensions.cpp:264-286: the dagoth_ur_1 remote-access workaround lookup (activeOnly, required=false).
        default boolean dagothUrRemoteLookupEmpty(String id) {
            return false;
        }

        default void logWarning(String message) {
        }

        // statsextensions.cpp:457-494: player NpcStats bounty plus crime-id recording at zero.
        default int getBounty() {
            return 0;
        }

        default void setBounty(int value) {
        }

        default void recordCrimeId() {
        }

        // statsextensions.cpp:510-552,600-605: spell store, known/active spell lists, selected spell.
        default int getSpellType(String spellId) {
            return ST_SPELL;
        }

        default boolean hasSpell(String id, String spellId) {
            return false;
        }

        default void addKnownSpell(String id, String spellId) {
        }

        default void addActiveSpell(String id, String spellId) {
        }

        default void applyLoopingParticles(String id) {
        }

        default void removeKnownSpell(String id, String spellId) {
        }

        default void removeEffectsBySpell(String id, String spellId) {
        }

        default void purgeEffect(String id, int effectIndex) {
        }

        default String getSelectedSpell() {
            return "";
        }

        default void unsetSelectedSpell() {
        }

        // statsextensions.cpp:629,659,697,727: ESMStore Faction::find existence check (throws in C++ when missing).
        default void requireFaction(String factionId) {
        }

        // statsextensions.cpp:631-635,661-673,699-703: player faction membership/rank.
        default void playerJoinFaction(String factionId) {
        }

        default boolean playerInFaction(String factionId) {
            return false;
        }

        // npcstats.cpp:91-98 @ f4bec41: absent reads -1, not 0.
        default int getPlayerFactionRank(String factionId) {
            return -1;
        }

        default void setPlayerFactionRank(String factionId, int rank) {
        }

        // statsextensions.cpp:38,724,973,1003,1029,1045,1077: primary faction of the target actor.
        default String getPrimaryFaction(String id) {
            return "";
        }

        default int getPrimaryFactionRank(String id) {
            return 0;
        }

        // statsextensions.cpp:752-787: disposition pools (base for writes, derived for reads).
        default int getBaseDisposition(String id) {
            return 0;
        }

        default void setBaseDisposition(String id, int value) {
        }

        default int getDerivedDisposition(String id) {
            return 0;
        }

        // statsextensions.cpp:796: MechanicsManager::countDeaths; :953 player werewolf kills.
        default int countDeaths(String id) {
            return 0;
        }

        default int getWerewolfKills() {
            return 0;
        }

        // statsextensions.cpp:824-888: player faction reputation.
        default int getPlayerFactionReputation(String factionId) {
            return 0;
        }

        default void setPlayerFactionReputation(String factionId, int value) {
        }

        // statsextensions.cpp:900-943: diseases and NPC race (base record race id).
        default boolean hasCommonDisease(String id) {
            return false;
        }

        default boolean hasBlightDisease(String id) {
            return false;
        }

        default String getRace(String id) {
            return "";
        }

        // statsextensions.cpp:976-1033: player expelled state.
        default boolean getPlayerExpelled(String factionId) {
            return false;
        }

        default void expellPlayer(String factionId) {
        }

        default void clearPlayerExpelled(String factionId) {
        }

        // statsextensions.cpp:1057-1099: target NPC faction rank pools.
        default int getActorFactionRank(String id, String factionId) {
            return -1;
        }

        default void setActorFactionRank(String id, String factionId, int rank) {
        }

        default void actorJoinFaction(String id, String factionId) {
        }

        // statsextensions.cpp:1111-1160: death/murder one-shot flags and knockout frame state.
        default boolean hasDied(String id) {
            return false;
        }

        default void clearHasDied(String id) {
        }

        default boolean hasBeenMurdered(String id) {
            return false;
        }

        default void clearHasBeenMurdered(String id) {
        }

        default boolean getKnockedDownOneFrame(String id) {
            return false;
        }

        // statsextensions.cpp:1170-1197: werewolf state through the mechanics manager.
        default boolean isWerewolf(String id) {
            return false;
        }

        default void setWerewolf(String id, boolean value) {
        }

        default void applyWerewolfAcrobatics(String id) {
        }

        // statsextensions.cpp:1212-1246: resurrect world/window dance, in C++ branch order.
        default boolean isDead(String id) {
            return false;
        }

        default void resurrect(String id) {
        }

        default boolean gameEnded() {
            return false;
        }

        default void resumeGame() {
        }

        default boolean wasEnabled(String id) {
            return false;
        }

        default void undeleteObject(String id) {
        }

        default boolean containerGuiOpen() {
            return false;
        }

        default void onDeleteCustomData(String id) {
        }

        default void disableObject(String id) {
        }

        default void updateBaseRecord(String id) {
        }

        default void forceLootMode(String id) {
        }

        default void removeContainerScripts(String id) {
        }

        default void clearCustomData(String id) {
        }

        default void enableObject(String id) {
        }

        // statsextensions.cpp:1286-1413: MagicEffects magnitudes/modifiers keyed by effect RefId string.
        default float getEffectMagnitude(String id, String effectId) {
            return 0f;
        }

        default float getEffectModifier(String id, String effectId) {
            return 0f;
        }

        default void modifyEffectBase(String id, String effectId, int diff) {
        }
    }

    /** One compiler keyword row (components/compiler/extensions.hpp:42-57 @ f4bec41). */
    public static final class Keyword {
        public final String name;
        public final boolean function;
        public final char returnType;
        public final String args;
        public final int code;
        public final int codeExplicit;

        public Keyword(String name, boolean function, char returnType, String args, int code, int codeExplicit) {
            this.name = name;
            this.function = function;
            this.returnType = returnType;
            this.args = args;
            this.code = code;
            this.codeExplicit = codeExplicit;
        }
    }

    private StatsExtensions() {
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:80-94 @ f4bec41
    public static final class OpGetLevel implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetLevel(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = -1;
            if (callbacks.isActor(ptr)) {
                value = callbacks.getLevel(ptr);
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:96-110 @ f4bec41
    public static final class OpSetLevel implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetLevel(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.isActor(ptr)) {
                callbacks.setLevel(ptr, value);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:112-133 @ f4bec41
    public static final class OpGetAttribute implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpGetAttribute(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = 0f;
            if (callbacks.isActor(ptr)) {
                value = callbacks.getAttribute(ptr, index).getModified();
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:135-160 @ f4bec41
    public static final class OpSetAttribute implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpSetAttribute(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            AttributeValue attribute = callbacks.getAttribute(ptr, index);
            attribute.setBase(value, true);
            callbacks.setAttribute(ptr, index, attribute);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:162-187 @ f4bec41
    public static final class OpModAttribute implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpModAttribute(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            AttributeValue attribute = callbacks.getAttribute(ptr, index);
            modStat(attribute, value);
            callbacks.setAttribute(ptr, index, attribute);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:189-219 @ f4bec41
    public static final class OpGetDynamic implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpGetDynamic(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = 0f;
            if (index == 0 && callbacks.hasItemHealth(ptr)) {
                value = callbacks.getItemMaxHealth(ptr);
            } else if (callbacks.isActor(ptr)) {
                value = callbacks.getDynamic(ptr, index).getCurrent();
                if (index == 1 && value < 0) {
                    value = 0;
                }
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:221-249 @ f4bec41
    public static final class OpSetDynamic implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpSetDynamic(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            DynamicStat stat = new DynamicStat(callbacks.getDynamic(ptr, index));
            stat.setBase(value);
            stat.setCurrent(stat.getModified(false), true, true);
            callbacks.setDynamic(ptr, index, stat);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:251-301 @ f4bec41
    public static final class OpModDynamic implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpModDynamic(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int peek = explicit ? runtime.get(0).intValue : 0;
            String ptr = target(runtime, explicit);
            float diff = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            if (explicit && ptr.equalsIgnoreCase("dagoth_ur_1")) {
                runtime.push(peek);
                if (callbacks.dagothUrRemoteLookupEmpty(ptr)) {
                    callbacks.logWarning("Warning: Compensating for broken script in Morrowind.esm by "
                        + "ignoring remote access to dagoth_ur_1");
                    return;
                }
                runtime.pop();
            }
            DynamicStat stat = callbacks.getDynamic(ptr, index);
            float current = stat.getCurrent();
            float base = diff + stat.getBase();
            if (index != 2) {
                base = Math.max(base, 0f);
            }
            stat.setBase(base);
            stat.setCurrent(diff + current, true, true);
            callbacks.setDynamic(ptr, index, stat);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:303-343 @ f4bec41
    public static final class OpModCurrentDynamic implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpModCurrentDynamic(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float diff = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            float current = callbacks.getDynamic(ptr, index).getCurrent();
            DynamicStat stat = new DynamicStat(callbacks.getDynamic(ptr, index));
            boolean allowDecreaseBelowZero = false;
            if (index == 2) {
                allowDecreaseBelowZero = true;
                if (diff + current <= 0.f) {
                    callbacks.setKnockedDown(ptr, true);
                }
            }
            stat.setCurrent(diff + current, allowDecreaseBelowZero);
            callbacks.setDynamic(ptr, index, stat);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:345-370 @ f4bec41
    public static final class OpGetDynamicGetRatio implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpGetDynamicGetRatio(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isActor(ptr)) {
                runtime.push(0.f);
                return;
            }
            runtime.push(callbacks.getDynamic(ptr, index).getRatio(false));
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:372-397 @ f4bec41
    public static final class OpGetSkill implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpGetSkill(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isActor(ptr)) {
                runtime.push(0.f);
                return;
            }
            runtime.push(callbacks.getSkill(ptr, index));
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:399-424 @ f4bec41
    public static final class OpSetSkill implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpSetSkill(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isNpc(ptr)) {
                return;
            }
            callbacks.setSkillBase(ptr, index, value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:426-450 @ f4bec41
    public static final class OpModSkill implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final int index;
        private final Callbacks callbacks;

        public OpModSkill(boolean explicit, int index, Callbacks callbacks) {
            this.explicit = explicit;
            this.index = index;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float value = runtime.get(0).floatValue;
            runtime.pop();
            if (!callbacks.isNpc(ptr)) {
                return;
            }
            AttributeValue skill = callbacks.getSkillValue(ptr, index);
            modStat(skill, value);
            callbacks.setSkillValue(ptr, index, skill);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:452-461 @ f4bec41
    public static final class OpGetPcCrimeLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcCrimeLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push((float) callbacks.getBounty());
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:463-478 @ f4bec41
    public static final class OpSetPcCrimeLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetPcCrimeLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int bounty = (int) runtime.get(0).floatValue;
            runtime.pop();
            callbacks.setBounty(bounty);
            if (bounty == 0) {
                callbacks.recordCrimeId();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:480-494 @ f4bec41
    public static final class OpModPcCrimeLevel implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpModPcCrimeLevel(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int bounty = Math.max(0, (int) runtime.get(0).floatValue + callbacks.getBounty());
            callbacks.setBounty(bounty);
            runtime.pop();
            if (bounty == 0) {
                callbacks.recordCrimeId();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:496-523 @ f4bec41
    public static final class OpAddSpell implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAddSpell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.addKnownSpell(ptr, id);
            int type = callbacks.getSpellType(id);
            if (type != ST_SPELL && type != ST_POWER) {
                callbacks.addActiveSpell(ptr, id);
                callbacks.applyLoopingParticles(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:525-553 @ f4bec41
    public static final class OpRemoveSpell implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRemoveSpell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.removeKnownSpell(ptr, id);
            int type = callbacks.getSpellType(id);
            if (type == ST_ABILITY || type == ST_BLIGHT || type == ST_CURSE || type == ST_DISEASE) {
                callbacks.removeEffectsBySpell(ptr, id);
            }
            if (callbacks.isPlayer(ptr) && id.equalsIgnoreCase(callbacks.getSelectedSpell())) {
                callbacks.unsetSelectedSpell();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:555-569 @ f4bec41
    public static final class OpRemoveSpellEffects implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRemoveSpellEffects(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String spellid = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (callbacks.isActor(ptr)) {
                callbacks.removeEffectsBySpell(ptr, spellid);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:571-586 @ f4bec41
    public static final class OpRemoveEffects implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRemoveEffects(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int effectId = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.isActor(ptr)) {
                callbacks.purgeEffect(ptr, effectId);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:588-607 @ f4bec41
    public static final class OpGetSpell implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetSpell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int value = 0;
            if (callbacks.isActor(ptr) && callbacks.hasSpell(ptr, id)) {
                value = 1;
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:609-637 @ f4bec41
    public static final class OpPcJoinFaction implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcJoinFaction(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String actor = target(runtime, explicit);
            String factionId;
            if (arg0 == 0) {
                factionId = getDialogueActorFaction(actor, callbacks);
            } else {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            }
            callbacks.requireFaction(factionId);
            if (!factionId.isEmpty()) {
                callbacks.playerJoinFaction(factionId);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:639-675 @ f4bec41
    public static final class OpPcRaiseRank implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcRaiseRank(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String actor = target(runtime, explicit);
            String factionId;
            if (arg0 == 0) {
                factionId = getDialogueActorFaction(actor, callbacks);
            } else {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            }
            callbacks.requireFaction(factionId);
            if (!factionId.isEmpty()) {
                if (!callbacks.playerInFaction(factionId)) {
                    callbacks.playerJoinFaction(factionId);
                } else {
                    int currentRank = callbacks.getPlayerFactionRank(factionId);
                    callbacks.setPlayerFactionRank(factionId, currentRank + 1);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:677-706 @ f4bec41
    public static final class OpPcLowerRank implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcLowerRank(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String actor = target(runtime, explicit);
            String factionId;
            if (arg0 == 0) {
                factionId = getDialogueActorFaction(actor, callbacks);
            } else {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            }
            callbacks.requireFaction(factionId);
            if (!factionId.isEmpty()) {
                int currentRank = callbacks.getPlayerFactionRank(factionId);
                callbacks.setPlayerFactionRank(factionId, currentRank - 1);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:708-739 @ f4bec41
    public static final class OpGetPcRank implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetPcRank(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String factionId;
            if (arg0 > 0) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = callbacks.getPrimaryFaction(ptr);
            }
            callbacks.requireFaction(factionId);
            if (factionId != null && !factionId.isEmpty()) {
                runtime.push(callbacks.getPlayerFactionRank(factionId));
            } else {
                runtime.push(-1);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:741-758 @ f4bec41
    public static final class OpModDisposition implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpModDisposition(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.isNpc(ptr)) {
                callbacks.setBaseDisposition(ptr, callbacks.getBaseDisposition(ptr) + value);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:760-774 @ f4bec41
    public static final class OpSetDisposition implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetDisposition(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            if (callbacks.isNpc(ptr)) {
                callbacks.setBaseDisposition(ptr, value);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:776-789 @ f4bec41
    public static final class OpGetDisposition implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetDisposition(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isNpc(ptr)) {
                runtime.push(0);
            } else {
                runtime.push(callbacks.getDerivedDisposition(ptr));
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:791-799 @ f4bec41
    public static final class OpGetDeadCount implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetDeadCount(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.get(0).intValue = callbacks.countDeaths(id);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:801-827 @ f4bec41
    public static final class OpGetPcFacRep implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetPcFacRep(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String factionId;
            if (arg0 == 1) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = getDialogueActorFaction(ptr, callbacks);
            }
            if (factionId.isEmpty()) {
                throw new RuntimeException("failed to determine faction");
            }
            runtime.push(callbacks.getPlayerFactionReputation(factionId));
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:829-858 @ f4bec41
    public static final class OpSetPcFacRep implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetPcFacRep(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            String factionId;
            if (arg0 == 1) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = getDialogueActorFaction(ptr, callbacks);
            }
            if (factionId.isEmpty()) {
                throw new RuntimeException("failed to determine faction");
            }
            callbacks.setPlayerFactionReputation(factionId, value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:860-890 @ f4bec41
    public static final class OpModPcFacRep implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpModPcFacRep(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            int value = runtime.get(0).intValue;
            runtime.pop();
            String factionId;
            if (arg0 == 1) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = getDialogueActorFaction(ptr, callbacks);
            }
            if (factionId.isEmpty()) {
                throw new RuntimeException("failed to determine faction");
            }
            callbacks.setPlayerFactionReputation(factionId,
                callbacks.getPlayerFactionReputation(factionId) + value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:892-905 @ f4bec41
    public static final class OpGetCommonDisease implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetCommonDisease(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isActor(ptr)) {
                runtime.push(callbacks.hasCommonDisease(ptr) ? 1 : 0);
            } else {
                runtime.push(0);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:907-920 @ f4bec41
    public static final class OpGetBlightDisease implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetBlightDisease(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isActor(ptr)) {
                runtime.push(callbacks.hasBlightDisease(ptr) ? 1 : 0);
            } else {
                runtime.push(0);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:922-944 @ f4bec41
    public static final class OpGetRace implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetRace(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String race = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (callbacks.isNpc(ptr)) {
                runtime.push(race.equalsIgnoreCase(callbacks.getRace(ptr)) ? 1 : 0);
            } else {
                runtime.push(0);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:946-955 @ f4bec41
    public static final class OpGetWerewolfKills implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetWerewolfKills(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getWerewolfKills());
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:957-985 @ f4bec41
    public static final class OpPcExpelled implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcExpelled(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String factionId;
            if (arg0 > 0) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = callbacks.getPrimaryFaction(ptr);
            }
            if (factionId != null && !factionId.isEmpty()) {
                runtime.push(callbacks.getPlayerExpelled(factionId) ? 1 : 0);
            } else {
                runtime.push(0);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:987-1011 @ f4bec41
    public static final class OpPcExpell implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcExpell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String factionId;
            if (arg0 > 0) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = callbacks.getPrimaryFaction(ptr);
            }
            if (factionId != null && !factionId.isEmpty()) {
                callbacks.expellPlayer(factionId);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1013-1035 @ f4bec41
    public static final class OpPcClearExpelled implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpPcClearExpelled(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String factionId;
            if (arg0 > 0) {
                factionId = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
            } else {
                factionId = callbacks.getPrimaryFaction(ptr);
            }
            if (factionId != null && !factionId.isEmpty()) {
                callbacks.clearPlayerExpelled(factionId);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1037-1067 @ f4bec41
    public static final class OpRaiseRank implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRaiseRank(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String factionId = callbacks.getPrimaryFaction(ptr);
            if (factionId == null || factionId.isEmpty()) {
                return;
            }
            if (callbacks.isPlayer(ptr)) {
                return;
            }
            int currentRank = callbacks.getActorFactionRank(ptr, factionId);
            if (currentRank >= 0) {
                callbacks.setActorFactionRank(ptr, factionId, currentRank + 1);
            } else {
                int rank = callbacks.getPrimaryFactionRank(ptr);
                callbacks.actorJoinFaction(ptr, factionId);
                callbacks.setActorFactionRank(ptr, factionId, rank + 1);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1069-1101 @ f4bec41
    public static final class OpLowerRank implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpLowerRank(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String factionId = callbacks.getPrimaryFaction(ptr);
            if (factionId == null || factionId.isEmpty()) {
                return;
            }
            if (callbacks.isPlayer(ptr)) {
                return;
            }
            int currentRank = callbacks.getActorFactionRank(ptr, factionId);
            if (currentRank == 0) {
                return;
            } else if (currentRank > 0) {
                callbacks.setActorFactionRank(ptr, factionId, currentRank - 1);
            } else {
                int rank = callbacks.getPrimaryFactionRank(ptr);
                callbacks.actorJoinFaction(ptr, factionId);
                callbacks.setActorFactionRank(ptr, factionId, Math.max(0, rank - 1));
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1103-1123 @ f4bec41
    public static final class OpOnDeath implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpOnDeath(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = 0;
            if (callbacks.isActor(ptr)) {
                value = callbacks.hasDied(ptr) ? 1 : 0;
                if (value != 0) {
                    callbacks.clearHasDied(ptr);
                }
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1125-1145 @ f4bec41
    public static final class OpOnMurder implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpOnMurder(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = 0;
            if (callbacks.isActor(ptr)) {
                value = callbacks.hasBeenMurdered(ptr) ? 1 : 0;
                if (value != 0) {
                    callbacks.clearHasBeenMurdered(ptr);
                }
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1147-1161 @ f4bec41
    public static final class OpOnKnockout implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpOnKnockout(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int value = 0;
            if (callbacks.isActor(ptr)) {
                value = callbacks.getKnockedDownOneFrame(ptr) ? 1 : 0;
            }
            runtime.push(value);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1163-1175 @ f4bec41
    public static final class OpIsWerewolf implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpIsWerewolf(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isNpc(ptr)) {
                runtime.push(callbacks.isWerewolf(ptr) ? 1 : 0);
            } else {
                runtime.push(0);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1177-1187 @ f4bec41
    public static final class OpSetWerewolf implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final boolean set;
        private final Callbacks callbacks;

        public OpSetWerewolf(boolean explicit, boolean set, Callbacks callbacks) {
            this.explicit = explicit;
            this.set = set;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isNpc(ptr)) {
                callbacks.setWerewolf(ptr, set);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1189-1199 @ f4bec41
    public static final class OpSetWerewolfAcrobatics implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetWerewolfAcrobatics(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isNpc(ptr)) {
                callbacks.applyWerewolfAcrobatics(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1201-1249 @ f4bec41
    public static final class OpResurrect implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpResurrect(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isActor(ptr)) {
                return;
            }
            if (callbacks.isPlayer(ptr)) {
                callbacks.resurrect(ptr);
                if (callbacks.gameEnded()) {
                    callbacks.resumeGame();
                }
            } else if (callbacks.isDead(ptr)) {
                boolean wasEnabled = callbacks.wasEnabled(ptr);
                callbacks.undeleteObject(ptr);
                boolean wasOpen = callbacks.containerGuiOpen();
                callbacks.onDeleteCustomData(ptr);
                callbacks.disableObject(ptr);
                callbacks.updateBaseRecord(ptr);
                if (wasOpen && !callbacks.containerGuiOpen()) {
                    callbacks.resurrect(ptr);
                    callbacks.forceLootMode(ptr);
                } else {
                    callbacks.removeContainerScripts(ptr);
                    callbacks.clearCustomData(ptr);
                }
                if (wasEnabled) {
                    callbacks.enableObject(ptr);
                }
            }
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1251-1261 @ f4bec41
    public static final class OpGetStat implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetStat(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.pop();
            runtime.push(0);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1263-1302 @ f4bec41
    public static final class OpGetMagicEffect implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final String positiveEffect;
        private final String negativeEffect;
        private final Callbacks callbacks;

        public OpGetMagicEffect(boolean explicit, String positiveEffect, String negativeEffect,
                                Callbacks callbacks) {
            this.explicit = explicit;
            this.positiveEffect = positiveEffect;
            this.negativeEffect = negativeEffect;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.isActor(ptr)) {
                runtime.push(0);
                return;
            }
            float currentValue = magicEffectValue(ptr, positiveEffect, negativeEffect, callbacks);
            runtime.push((int) currentValue);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1304-1342 @ f4bec41
    public static final class OpSetMagicEffect implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final String positiveEffect;
        private final String negativeEffect;
        private final Callbacks callbacks;

        public OpSetMagicEffect(boolean explicit, String positiveEffect, String negativeEffect,
                                Callbacks callbacks) {
            this.explicit = explicit;
            this.positiveEffect = positiveEffect;
            this.negativeEffect = negativeEffect;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int arg = runtime.get(0).intValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            float currentValue = magicEffectValue(ptr, positiveEffect, negativeEffect, callbacks);
            callbacks.modifyEffectBase(ptr, positiveEffect, arg - (int) currentValue);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1344-1370 @ f4bec41
    public static final class OpModMagicEffect implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final String positiveEffect;
        private final String negativeEffect;
        private final Callbacks callbacks;

        public OpModMagicEffect(boolean explicit, String positiveEffect, String negativeEffect,
                                Callbacks callbacks) {
            this.explicit = explicit;
            this.positiveEffect = positiveEffect;
            this.negativeEffect = negativeEffect;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int arg = runtime.get(0).intValue;
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.modifyEffectBase(ptr, positiveEffect, arg);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1286-1297,1327-1338 @ f4bec41
    private static float magicEffectValue(String ptr, String positiveEffect, String negativeEffect,
                                          Callbacks callbacks) {
        float currentValue = callbacks.getEffectMagnitude(ptr, positiveEffect);
        if (!negativeEffect.isEmpty()) {
            currentValue -= callbacks.getEffectMagnitude(ptr, negativeEffect);
        }
        if (positiveEffect.equals("ResistFire")) {
            currentValue += callbacks.getEffectMagnitude(ptr, "FireShield");
        }
        if (positiveEffect.equals("ResistShock")) {
            currentValue += callbacks.getEffectMagnitude(ptr, "LightningShield");
        }
        if (positiveEffect.equals("ResistFrost")) {
            currentValue += callbacks.getEffectMagnitude(ptr, "FrostShield");
        }
        return currentValue;
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1372-1383 @ f4bec41
    public static final class OpGetPcVisionBonus implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcVisionBonus(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String player = callbacks.getPlayerId();
            float nightEye = callbacks.getEffectMagnitude(player, "NightEye");
            runtime.push(Math.max(0.f, Math.min(1.f, nightEye / 100.f)));
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1385-1398 @ f4bec41
    public static final class OpSetPcVisionBonus implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetPcVisionBonus(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float arg = runtime.get(0).floatValue;
            runtime.pop();
            String player = callbacks.getPlayerId();
            float delta = Math.max(0.f, Math.min(100.f, arg * 100.f))
                - callbacks.getEffectMagnitude(player, "NightEye");
            callbacks.modifyEffectBase(player, "NightEye", (int) delta);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1400-1415 @ f4bec41
    public static final class OpModPcVisionBonus implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpModPcVisionBonus(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float arg = runtime.get(0).floatValue;
            runtime.pop();
            String player = callbacks.getPlayerId();
            float magnitude = callbacks.getEffectMagnitude(player, "NightEye");
            float modifier = callbacks.getEffectModifier(player, "NightEye");
            float newBase = Math.max(0.f, Math.min(100.f, magnitude + arg * 100.f));
            newBase -= modifier;
            float delta = Math.max(0.f, Math.min(100.f, newBase)) - magnitude;
            callbacks.modifyEffectBase(player, "NightEye", (int) delta);
        }
    }

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1572-1597 @ f4bec41 (positive, negative pairs; "" = RefId())
    private static final String[][] MAGIC_EFFECTS = {
        { "ResistMagicka", "WeaknessToMagicka" },
        { "ResistFire", "WeaknessToFire" },
        { "ResistFrost", "WeaknessToFrost" },
        { "ResistShock", "WeaknessToShock" },
        { "ResistCommonDisease", "WeaknessToCommonDisease" },
        { "ResistBlightDisease", "WeaknessToBlightDisease" },
        { "ResistCorprusDisease", "WeaknessToCorprusDisease" },
        { "ResistPoison", "WeaknessToPoison" },
        { "ResistParalysis", "" },
        { "ResistNormalWeapons", "WeaknessToNormalWeapons" },
        { "WaterBreathing", "" },
        { "Chameleon", "" },
        { "WaterWalking", "" },
        { "SwiftSwim", "" },
        { "Jump", "" },
        { "Levitate", "" },
        { "Shield", "" },
        { "Sound", "" },
        { "Silence", "" },
        { "Blind", "" },
        { "Paralyze", "" },
        { "Invisibility", "" },
        { "FortifyAttack", "" },
        { "Sanctuary", "" },
    };

    // OpenMW apps/openmw/mwscript/statsextensions.cpp:1423-1623 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        for (int i = 0; i < 8; i++) {
            put5(segment5, OPCODE_GET_ATTRIBUTE + i, new OpGetAttribute(false, i, callbacks));
            put5(segment5, OPCODE_GET_ATTRIBUTE_EXPLICIT + i, new OpGetAttribute(true, i, callbacks));
            put5(segment5, OPCODE_SET_ATTRIBUTE + i, new OpSetAttribute(false, i, callbacks));
            put5(segment5, OPCODE_SET_ATTRIBUTE_EXPLICIT + i, new OpSetAttribute(true, i, callbacks));
            put5(segment5, OPCODE_MOD_ATTRIBUTE + i, new OpModAttribute(false, i, callbacks));
            put5(segment5, OPCODE_MOD_ATTRIBUTE_EXPLICIT + i, new OpModAttribute(true, i, callbacks));
        }
        for (int i = 0; i < 3; i++) {
            put5(segment5, OPCODE_GET_DYNAMIC + i, new OpGetDynamic(false, i, callbacks));
            put5(segment5, OPCODE_GET_DYNAMIC_EXPLICIT + i, new OpGetDynamic(true, i, callbacks));
            put5(segment5, OPCODE_SET_DYNAMIC + i, new OpSetDynamic(false, i, callbacks));
            put5(segment5, OPCODE_SET_DYNAMIC_EXPLICIT + i, new OpSetDynamic(true, i, callbacks));
            put5(segment5, OPCODE_MOD_DYNAMIC + i, new OpModDynamic(false, i, callbacks));
            put5(segment5, OPCODE_MOD_DYNAMIC_EXPLICIT + i, new OpModDynamic(true, i, callbacks));
            put5(segment5, OPCODE_MOD_CURRENT_DYNAMIC + i, new OpModCurrentDynamic(false, i, callbacks));
            put5(segment5, OPCODE_MOD_CURRENT_DYNAMIC_EXPLICIT + i, new OpModCurrentDynamic(true, i, callbacks));
            put5(segment5, OPCODE_GET_DYNAMIC_GET_RATIO + i, new OpGetDynamicGetRatio(false, i, callbacks));
            put5(segment5, OPCODE_GET_DYNAMIC_GET_RATIO_EXPLICIT + i, new OpGetDynamicGetRatio(true, i, callbacks));
        }
        for (int i = 0; i < 27; i++) {
            put5(segment5, OPCODE_GET_SKILL + i, new OpGetSkill(false, i, callbacks));
            put5(segment5, OPCODE_GET_SKILL_EXPLICIT + i, new OpGetSkill(true, i, callbacks));
            put5(segment5, OPCODE_SET_SKILL + i, new OpSetSkill(false, i, callbacks));
            put5(segment5, OPCODE_SET_SKILL_EXPLICIT + i, new OpSetSkill(true, i, callbacks));
            put5(segment5, OPCODE_MOD_SKILL + i, new OpModSkill(false, i, callbacks));
            put5(segment5, OPCODE_MOD_SKILL_EXPLICIT + i, new OpModSkill(true, i, callbacks));
        }
        put5(segment5, OPCODE_GET_PC_CRIME_LEVEL, new OpGetPcCrimeLevel(callbacks));
        put5(segment5, OPCODE_SET_PC_CRIME_LEVEL, new OpSetPcCrimeLevel(callbacks));
        put5(segment5, OPCODE_MOD_PC_CRIME_LEVEL, new OpModPcCrimeLevel(callbacks));
        put5(segment5, OPCODE_ADD_SPELL, new OpAddSpell(false, callbacks));
        put5(segment5, OPCODE_ADD_SPELL_EXPLICIT, new OpAddSpell(true, callbacks));
        put5(segment5, OPCODE_REMOVE_SPELL, new OpRemoveSpell(false, callbacks));
        put5(segment5, OPCODE_REMOVE_SPELL_EXPLICIT, new OpRemoveSpell(true, callbacks));
        put5(segment5, OPCODE_REMOVE_SPELL_EFFECTS, new OpRemoveSpellEffects(false, callbacks));
        put5(segment5, OPCODE_REMOVE_SPELL_EFFECTS_EXPLICIT, new OpRemoveSpellEffects(true, callbacks));
        put5(segment5, OPCODE_RESURRECT, new OpResurrect(false, callbacks));
        put5(segment5, OPCODE_RESURRECT_EXPLICIT, new OpResurrect(true, callbacks));
        put5(segment5, OPCODE_REMOVE_EFFECTS, new OpRemoveEffects(false, callbacks));
        put5(segment5, OPCODE_REMOVE_EFFECTS_EXPLICIT, new OpRemoveEffects(true, callbacks));
        put5(segment5, OPCODE_GET_SPELL, new OpGetSpell(false, callbacks));
        put5(segment5, OPCODE_GET_SPELL_EXPLICIT, new OpGetSpell(true, callbacks));
        put3(segment3, OPCODE_PC_RAISE_RANK, new OpPcRaiseRank(false, callbacks));
        put3(segment3, OPCODE_PC_LOWER_RANK, new OpPcLowerRank(false, callbacks));
        put3(segment3, OPCODE_PC_JOIN_FACTION, new OpPcJoinFaction(false, callbacks));
        put3(segment3, OPCODE_PC_RAISE_RANK_EXPLICIT, new OpPcRaiseRank(true, callbacks));
        put3(segment3, OPCODE_PC_LOWER_RANK_EXPLICIT, new OpPcLowerRank(true, callbacks));
        put3(segment3, OPCODE_PC_JOIN_FACTION_EXPLICIT, new OpPcJoinFaction(true, callbacks));
        put3(segment3, OPCODE_GET_PC_RANK, new OpGetPcRank(false, callbacks));
        put3(segment3, OPCODE_GET_PC_RANK_EXPLICIT, new OpGetPcRank(true, callbacks));
        put5(segment5, OPCODE_MOD_DISPOSITION, new OpModDisposition(false, callbacks));
        put5(segment5, OPCODE_MOD_DISPOSITION_EXPLICIT, new OpModDisposition(true, callbacks));
        put5(segment5, OPCODE_SET_DISPOSITION, new OpSetDisposition(false, callbacks));
        put5(segment5, OPCODE_SET_DISPOSITION_EXPLICIT, new OpSetDisposition(true, callbacks));
        put5(segment5, OPCODE_GET_DISPOSITION, new OpGetDisposition(false, callbacks));
        put5(segment5, OPCODE_GET_DISPOSITION_EXPLICIT, new OpGetDisposition(true, callbacks));
        put5(segment5, OPCODE_GET_LEVEL, new OpGetLevel(false, callbacks));
        put5(segment5, OPCODE_GET_LEVEL_EXPLICIT, new OpGetLevel(true, callbacks));
        put5(segment5, OPCODE_SET_LEVEL, new OpSetLevel(false, callbacks));
        put5(segment5, OPCODE_SET_LEVEL_EXPLICIT, new OpSetLevel(true, callbacks));
        put5(segment5, OPCODE_GET_DEAD_COUNT, new OpGetDeadCount(callbacks));
        put3(segment3, OPCODE_GET_PC_FAC_REP, new OpGetPcFacRep(false, callbacks));
        put3(segment3, OPCODE_GET_PC_FAC_REP_EXPLICIT, new OpGetPcFacRep(true, callbacks));
        put3(segment3, OPCODE_SET_PC_FAC_REP, new OpSetPcFacRep(false, callbacks));
        put3(segment3, OPCODE_SET_PC_FAC_REP_EXPLICIT, new OpSetPcFacRep(true, callbacks));
        put3(segment3, OPCODE_MOD_PC_FAC_REP, new OpModPcFacRep(false, callbacks));
        put3(segment3, OPCODE_MOD_PC_FAC_REP_EXPLICIT, new OpModPcFacRep(true, callbacks));
        put5(segment5, OPCODE_GET_COMMON_DISEASE, new OpGetCommonDisease(false, callbacks));
        put5(segment5, OPCODE_GET_COMMON_DISEASE_EXPLICIT, new OpGetCommonDisease(true, callbacks));
        put5(segment5, OPCODE_GET_BLIGHT_DISEASE, new OpGetBlightDisease(false, callbacks));
        put5(segment5, OPCODE_GET_BLIGHT_DISEASE_EXPLICIT, new OpGetBlightDisease(true, callbacks));
        put5(segment5, OPCODE_GET_RACE, new OpGetRace(false, callbacks));
        put5(segment5, OPCODE_GET_RACE_EXPLICIT, new OpGetRace(true, callbacks));
        put5(segment5, OPCODE_GET_WEREWOLF_KILLS, new OpGetWerewolfKills(callbacks));
        put3(segment3, OPCODE_PC_EXPELLED, new OpPcExpelled(false, callbacks));
        put3(segment3, OPCODE_PC_EXPELLED_EXPLICIT, new OpPcExpelled(true, callbacks));
        put3(segment3, OPCODE_PC_EXPELL, new OpPcExpell(false, callbacks));
        put3(segment3, OPCODE_PC_EXPELL_EXPLICIT, new OpPcExpell(true, callbacks));
        put3(segment3, OPCODE_PC_CLEAR_EXPELLED, new OpPcClearExpelled(false, callbacks));
        put3(segment3, OPCODE_PC_CLEAR_EXPELLED_EXPLICIT, new OpPcClearExpelled(true, callbacks));
        put5(segment5, OPCODE_RAISE_RANK, new OpRaiseRank(false, callbacks));
        put5(segment5, OPCODE_RAISE_RANK_EXPLICIT, new OpRaiseRank(true, callbacks));
        put5(segment5, OPCODE_LOWER_RANK, new OpLowerRank(false, callbacks));
        put5(segment5, OPCODE_LOWER_RANK_EXPLICIT, new OpLowerRank(true, callbacks));
        put5(segment5, OPCODE_ON_DEATH, new OpOnDeath(false, callbacks));
        put5(segment5, OPCODE_ON_DEATH_EXPLICIT, new OpOnDeath(true, callbacks));
        put5(segment5, OPCODE_ON_MURDER, new OpOnMurder(false, callbacks));
        put5(segment5, OPCODE_ON_MURDER_EXPLICIT, new OpOnMurder(true, callbacks));
        put5(segment5, OPCODE_ON_KNOCKOUT, new OpOnKnockout(false, callbacks));
        put5(segment5, OPCODE_ON_KNOCKOUT_EXPLICIT, new OpOnKnockout(true, callbacks));
        put5(segment5, OPCODE_IS_WEREWOLF, new OpIsWerewolf(false, callbacks));
        put5(segment5, OPCODE_IS_WEREWOLF_EXPLICIT, new OpIsWerewolf(true, callbacks));
        put5(segment5, OPCODE_BECOME_WEREWOLF, new OpSetWerewolf(false, true, callbacks));
        put5(segment5, OPCODE_BECOME_WEREWOLF_EXPLICIT, new OpSetWerewolf(true, true, callbacks));
        put5(segment5, OPCODE_UNDO_WEREWOLF, new OpSetWerewolf(false, false, callbacks));
        put5(segment5, OPCODE_UNDO_WEREWOLF_EXPLICIT, new OpSetWerewolf(true, false, callbacks));
        put5(segment5, OPCODE_SET_WEREWOLF_ACROBATICS, new OpSetWerewolfAcrobatics(false, callbacks));
        put5(segment5, OPCODE_SET_WEREWOLF_ACROBATICS_EXPLICIT, new OpSetWerewolfAcrobatics(true, callbacks));
        put5(segment5, OPCODE_GET_STAT, new OpGetStat(false, callbacks));
        put5(segment5, OPCODE_GET_STAT_EXPLICIT, new OpGetStat(true, callbacks));
        for (int i = 0; i < 24; i++) {
            String positive = MAGIC_EFFECTS[i][0];
            String negative = MAGIC_EFFECTS[i][1];
            put5(segment5, OPCODE_GET_MAGIC_EFFECT + i, new OpGetMagicEffect(false, positive, negative, callbacks));
            put5(segment5, OPCODE_GET_MAGIC_EFFECT_EXPLICIT + i,
                new OpGetMagicEffect(true, positive, negative, callbacks));
            put5(segment5, OPCODE_SET_MAGIC_EFFECT + i, new OpSetMagicEffect(false, positive, negative, callbacks));
            put5(segment5, OPCODE_SET_MAGIC_EFFECT_EXPLICIT + i,
                new OpSetMagicEffect(true, positive, negative, callbacks));
            put5(segment5, OPCODE_MOD_MAGIC_EFFECT + i, new OpModMagicEffect(false, positive, negative, callbacks));
            put5(segment5, OPCODE_MOD_MAGIC_EFFECT_EXPLICIT + i,
                new OpModMagicEffect(true, positive, negative, callbacks));
        }
        put5(segment5, OPCODE_GET_PC_VISION_BONUS, new OpGetPcVisionBonus(callbacks));
        put5(segment5, OPCODE_SET_PC_VISION_BONUS, new OpSetPcVisionBonus(callbacks));
        put5(segment5, OPCODE_MOD_PC_VISION_BONUS, new OpModPcVisionBonus(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:371-508 @ f4bec41
    public static List<Keyword> keywords() {
        String[] attributes = { "strength", "intelligence", "willpower", "agility", "speed", "endurance",
            "personality", "luck" };
        String[] dynamics = { "health", "magicka", "fatigue" };
        String[] skills = { "block", "armorer", "mediumarmor", "heavyarmor", "bluntweapon", "longblade", "axe",
            "spear", "athletics", "enchant", "destruction", "alteration", "illusion", "conjuration", "mysticism",
            "restoration", "alchemy", "unarmored", "security", "sneak", "acrobatics", "lightarmor", "shortblade",
            "marksman", "mercantile", "speechcraft", "handtohand" };
        String[] magicEffects = { "resistmagicka", "resistfire", "resistfrost", "resistshock", "resistdisease",
            "resistblight", "resistcorprus", "resistpoison", "resistparalysis", "resistnormalweapons",
            "waterbreathing", "chameleon", "waterwalking", "swimspeed", "superjump", "flying", "armorbonus",
            "castpenalty", "silence", "blindness", "paralysis", "invisible", "attackbonus", "defendbonus" };
        List<Keyword> keywords = new ArrayList<>();
        for (int i = 0; i < attributes.length; i++) {
            keywords.add(new Keyword("get" + attributes[i], true, 'f', "",
                OPCODE_GET_ATTRIBUTE + i, OPCODE_GET_ATTRIBUTE_EXPLICIT + i));
            keywords.add(new Keyword("set" + attributes[i], false, '\0', "f",
                OPCODE_SET_ATTRIBUTE + i, OPCODE_SET_ATTRIBUTE_EXPLICIT + i));
            keywords.add(new Keyword("mod" + attributes[i], false, '\0', "f",
                OPCODE_MOD_ATTRIBUTE + i, OPCODE_MOD_ATTRIBUTE_EXPLICIT + i));
        }
        for (int i = 0; i < dynamics.length; i++) {
            keywords.add(new Keyword("get" + dynamics[i], true, 'f', "x",
                OPCODE_GET_DYNAMIC + i, OPCODE_GET_DYNAMIC_EXPLICIT + i));
            keywords.add(new Keyword("set" + dynamics[i], false, '\0', "f",
                OPCODE_SET_DYNAMIC + i, OPCODE_SET_DYNAMIC_EXPLICIT + i));
            keywords.add(new Keyword("mod" + dynamics[i], false, '\0', "f",
                OPCODE_MOD_DYNAMIC + i, OPCODE_MOD_DYNAMIC_EXPLICIT + i));
            keywords.add(new Keyword("modcurrent" + dynamics[i], false, '\0', "f",
                OPCODE_MOD_CURRENT_DYNAMIC + i, OPCODE_MOD_CURRENT_DYNAMIC_EXPLICIT + i));
            keywords.add(new Keyword("get" + dynamics[i] + "getratio", true, 'f', "",
                OPCODE_GET_DYNAMIC_GET_RATIO + i, OPCODE_GET_DYNAMIC_GET_RATIO_EXPLICIT + i));
        }
        for (int i = 0; i < skills.length; i++) {
            keywords.add(new Keyword("get" + skills[i], true, 'f', "",
                OPCODE_GET_SKILL + i, OPCODE_GET_SKILL_EXPLICIT + i));
            keywords.add(new Keyword("set" + skills[i], false, '\0', "f",
                OPCODE_SET_SKILL + i, OPCODE_SET_SKILL_EXPLICIT + i));
            keywords.add(new Keyword("mod" + skills[i], false, '\0', "f",
                OPCODE_MOD_SKILL + i, OPCODE_MOD_SKILL_EXPLICIT + i));
        }
        for (int i = 0; i < magicEffects.length; i++) {
            keywords.add(new Keyword("get" + magicEffects[i], true, 'l', "",
                OPCODE_GET_MAGIC_EFFECT + i, OPCODE_GET_MAGIC_EFFECT_EXPLICIT + i));
            keywords.add(new Keyword("set" + magicEffects[i], false, '\0', "l",
                OPCODE_SET_MAGIC_EFFECT + i, OPCODE_SET_MAGIC_EFFECT_EXPLICIT + i));
            keywords.add(new Keyword("mod" + magicEffects[i], false, '\0', "l",
                OPCODE_MOD_MAGIC_EFFECT + i, OPCODE_MOD_MAGIC_EFFECT_EXPLICIT + i));
        }
        keywords.add(new Keyword("getpccrimelevel", true, 'f', "", OPCODE_GET_PC_CRIME_LEVEL, -1));
        keywords.add(new Keyword("setpccrimelevel", false, '\0', "f", OPCODE_SET_PC_CRIME_LEVEL, -1));
        keywords.add(new Keyword("modpccrimelevel", false, '\0', "f", OPCODE_MOD_PC_CRIME_LEVEL, -1));
        keywords.add(new Keyword("addspell", false, '\0', "cz", OPCODE_ADD_SPELL, OPCODE_ADD_SPELL_EXPLICIT));
        keywords.add(new Keyword("removespell", false, '\0', "cz",
            OPCODE_REMOVE_SPELL, OPCODE_REMOVE_SPELL_EXPLICIT));
        keywords.add(new Keyword("removespelleffects", false, '\0', "c",
            OPCODE_REMOVE_SPELL_EFFECTS, OPCODE_REMOVE_SPELL_EFFECTS_EXPLICIT));
        keywords.add(new Keyword("removeeffects", false, '\0', "l",
            OPCODE_REMOVE_EFFECTS, OPCODE_REMOVE_EFFECTS_EXPLICIT));
        keywords.add(new Keyword("resurrect", false, '\0', "", OPCODE_RESURRECT, OPCODE_RESURRECT_EXPLICIT));
        keywords.add(new Keyword("getspell", true, 'l', "c", OPCODE_GET_SPELL, OPCODE_GET_SPELL_EXPLICIT));
        keywords.add(new Keyword("pcraiserank", false, '\0', "/S",
            OPCODE_PC_RAISE_RANK, OPCODE_PC_RAISE_RANK_EXPLICIT));
        keywords.add(new Keyword("pclowerrank", false, '\0', "/S",
            OPCODE_PC_LOWER_RANK, OPCODE_PC_LOWER_RANK_EXPLICIT));
        keywords.add(new Keyword("pcjoinfaction", false, '\0', "/S",
            OPCODE_PC_JOIN_FACTION, OPCODE_PC_JOIN_FACTION_EXPLICIT));
        keywords.add(new Keyword("moddisposition", false, '\0', "l",
            OPCODE_MOD_DISPOSITION, OPCODE_MOD_DISPOSITION_EXPLICIT));
        keywords.add(new Keyword("setdisposition", false, '\0', "l",
            OPCODE_SET_DISPOSITION, OPCODE_SET_DISPOSITION_EXPLICIT));
        keywords.add(new Keyword("getdisposition", true, 'l', "",
            OPCODE_GET_DISPOSITION, OPCODE_GET_DISPOSITION_EXPLICIT));
        keywords.add(new Keyword("getpcrank", true, 'l', "/S", OPCODE_GET_PC_RANK, OPCODE_GET_PC_RANK_EXPLICIT));
        keywords.add(new Keyword("setlevel", false, '\0', "l", OPCODE_SET_LEVEL, OPCODE_SET_LEVEL_EXPLICIT));
        keywords.add(new Keyword("getlevel", true, 'l', "", OPCODE_GET_LEVEL, OPCODE_GET_LEVEL_EXPLICIT));
        keywords.add(new Keyword("getstat", true, 'l', "c", OPCODE_GET_STAT, OPCODE_GET_STAT_EXPLICIT));
        keywords.add(new Keyword("getdeadcount", true, 'l', "c", OPCODE_GET_DEAD_COUNT, -1));
        keywords.add(new Keyword("getpcfacrep", true, 'l', "/c",
            OPCODE_GET_PC_FAC_REP, OPCODE_GET_PC_FAC_REP_EXPLICIT));
        keywords.add(new Keyword("setpcfacrep", false, '\0', "l/c",
            OPCODE_SET_PC_FAC_REP, OPCODE_SET_PC_FAC_REP_EXPLICIT));
        keywords.add(new Keyword("modpcfacrep", false, '\0', "l/c",
            OPCODE_MOD_PC_FAC_REP, OPCODE_MOD_PC_FAC_REP_EXPLICIT));
        keywords.add(new Keyword("getcommondisease", true, 'l', "",
            OPCODE_GET_COMMON_DISEASE, OPCODE_GET_COMMON_DISEASE_EXPLICIT));
        keywords.add(new Keyword("getblightdisease", true, 'l', "",
            OPCODE_GET_BLIGHT_DISEASE, OPCODE_GET_BLIGHT_DISEASE_EXPLICIT));
        keywords.add(new Keyword("getrace", true, 'l', "c", OPCODE_GET_RACE, OPCODE_GET_RACE_EXPLICIT));
        keywords.add(new Keyword("getwerewolfkills", true, 'l', "", OPCODE_GET_WEREWOLF_KILLS, -1));
        keywords.add(new Keyword("pcexpelled", true, 'l', "/S", OPCODE_PC_EXPELLED, OPCODE_PC_EXPELLED_EXPLICIT));
        keywords.add(new Keyword("pcexpell", false, '\0', "/S", OPCODE_PC_EXPELL, OPCODE_PC_EXPELL_EXPLICIT));
        keywords.add(new Keyword("pcclearexpelled", false, '\0', "/S",
            OPCODE_PC_CLEAR_EXPELLED, OPCODE_PC_CLEAR_EXPELLED_EXPLICIT));
        keywords.add(new Keyword("raiserank", false, '\0', "x", OPCODE_RAISE_RANK, OPCODE_RAISE_RANK_EXPLICIT));
        keywords.add(new Keyword("lowerrank", false, '\0', "x", OPCODE_LOWER_RANK, OPCODE_LOWER_RANK_EXPLICIT));
        keywords.add(new Keyword("ondeath", true, 'l', "", OPCODE_ON_DEATH, OPCODE_ON_DEATH_EXPLICIT));
        keywords.add(new Keyword("onmurder", true, 'l', "", OPCODE_ON_MURDER, OPCODE_ON_MURDER_EXPLICIT));
        keywords.add(new Keyword("onknockout", true, 'l', "", OPCODE_ON_KNOCKOUT, OPCODE_ON_KNOCKOUT_EXPLICIT));
        keywords.add(new Keyword("iswerewolf", true, 'l', "", OPCODE_IS_WEREWOLF, OPCODE_IS_WEREWOLF_EXPLICIT));
        keywords.add(new Keyword("becomewerewolf", false, '\0', "",
            OPCODE_BECOME_WEREWOLF, OPCODE_BECOME_WEREWOLF_EXPLICIT));
        keywords.add(new Keyword("undowerewolf", false, '\0', "",
            OPCODE_UNDO_WEREWOLF, OPCODE_UNDO_WEREWOLF_EXPLICIT));
        keywords.add(new Keyword("setwerewolfacrobatics", false, '\0', "",
            OPCODE_SET_WEREWOLF_ACROBATICS, OPCODE_SET_WEREWOLF_ACROBATICS_EXPLICIT));
        keywords.add(new Keyword("getpcvisionbonus", true, 'f', "", OPCODE_GET_PC_VISION_BONUS, -1));
        keywords.add(new Keyword("setpcvisionbonus", false, '\0', "f", OPCODE_SET_PC_VISION_BONUS, -1));
        keywords.add(new Keyword("modpcvisionbonus", false, '\0', "f", OPCODE_MOD_PC_VISION_BONUS, -1));
        return keywords;
    }

    /** Target resolution (apps/openmw/mwscript/ref.cpp:10-26 @ f4bec41); see AnimationExtensions. */
    private static String target(MwRuntime runtime, boolean explicit) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            return id;
        }
        return runtime.getContext().getTarget();
    }

    private static void put5(Map<Integer, MwOpcode.Opcode0> segment, int code, MwOpcode.Opcode0 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 5:" + code);
        }
        segment.put(code, opcode);
    }

    private static void put3(Map<Integer, MwOpcode.Opcode1> segment, int code, MwOpcode.Opcode1 opcode) {
        if (segment.containsKey(code)) {
            throw new RuntimeException("duplicate opcode 3:" + code);
        }
        segment.put(code, opcode);
    }
}
