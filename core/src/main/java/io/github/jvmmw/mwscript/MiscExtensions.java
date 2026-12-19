/*
 * Ported to Java from OpenMW (https://openmw.org)
 * Original work Copyright (C) OpenMW Contributors
 * Java translation Copyright (C) 2026 JVM-MW contributors
 */
package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Misc opcodes (apps/openmw/mwscript/miscextensions.cpp:118-1940 @ f4bec41) and their
 * compiler keywords (components/compiler/extensions0.cpp:219-332 @ f4bec41). Opcode ids are
 * components/compiler/opcodes.hpp:211-333 @ f4bec41.
 *
 * <p>World, window-manager, sound, script-manager, mechanics and ESMStore services with no
 * Java source yet sit behind {@link Callbacks} (default no-op/false/zero/""); wiring replaces
 * that one install call. References and record ids travel as ref-id strings ("" = empty Ptr).
 * Render-mode tags travel as the MWRender enum suffixes ("CollisionDebug", "Wireframe", ...;
 * mwrender/rendermode.hpp:10-19 @ f4bec41).
 */
public final class MiscExtensions {

    // OpenMW components/compiler/opcodes.hpp:213-332 @ f4bec41
    public static final int OPCODE_XBOX = 0x200000c;
    public static final int OPCODE_ON_ACTIVATE = 0x200000d;
    public static final int OPCODE_ON_ACTIVATE_EXPLICIT = 0x2000306;
    public static final int OPCODE_ACTIVATE = 0x2000075;
    public static final int OPCODE_ACTIVATE_EXPLICIT = 0x2000244;
    public static final int OPCODE_LOCK = 0x20004;
    public static final int OPCODE_LOCK_EXPLICIT = 0x20005;
    public static final int OPCODE_UNLOCK = 0x200008c;
    public static final int OPCODE_UNLOCK_EXPLICIT = 0x200008d;
    public static final int OPCODE_TOGGLE_COLLISION_DEBUG = 0x2000132;
    public static final int OPCODE_TOGGLE_COLLISION_BOXES = 0x20001ac;
    public static final int OPCODE_TOGGLE_WIREFRAME = 0x200013b;
    public static final int OPCODE_FADE_IN = 0x200013c;
    public static final int OPCODE_FADE_OUT = 0x200013d;
    public static final int OPCODE_FADE_TO = 0x200013e;
    public static final int OPCODE_TOGGLE_WATER = 0x2000144;
    public static final int OPCODE_TOGGLE_WORLD = 0x20002f5;
    public static final int OPCODE_TOGGLE_PATHGRID = 0x2000146;
    public static final int OPCODE_DONTSAVE_OBJECT = 0x2000153;
    public static final int OPCODE_PC_FORCE_1ST_PERSON = 0x20002f6;
    public static final int OPCODE_PC_FORCE_3RD_PERSON = 0x20002f7;
    public static final int OPCODE_PC_GET_3RD_PERSON = 0x20002f8;
    public static final int OPCODE_TOGGLE_VANITY_MODE = 0x2000174;
    public static final int OPCODE_GET_PC_SLEEP = 0x200019f;
    public static final int OPCODE_GET_PC_JUMPING = 0x2000233;
    public static final int OPCODE_WAKE_UP_PC = 0x20001a2;
    public static final int OPCODE_GET_LOCKED = 0x20001c7;
    public static final int OPCODE_GET_LOCKED_EXPLICIT = 0x20001c8;
    public static final int OPCODE_GET_EFFECT = 0x20001cf;
    public static final int OPCODE_GET_EFFECT_EXPLICIT = 0x20001d0;
    public static final int OPCODE_BETA_COMMENT = 0x2002d;
    public static final int OPCODE_BETA_COMMENT_EXPLICIT = 0x2002e;
    public static final int OPCODE_ADD_SOUL_GEM = 0x20001f3;
    public static final int OPCODE_ADD_SOUL_GEM_EXPLICIT = 0x20001f4;
    public static final int OPCODE_REMOVE_SOUL_GEM = 0x20027;
    public static final int OPCODE_REMOVE_SOUL_GEM_EXPLICIT = 0x20028;
    public static final int OPCODE_DROP = 0x20001f8;
    public static final int OPCODE_DROP_EXPLICIT = 0x20001f9;
    public static final int OPCODE_DROP_SOUL_GEM = 0x20001fa;
    public static final int OPCODE_DROP_SOUL_GEM_EXPLICIT = 0x20001fb;
    public static final int OPCODE_GET_ATTACKED = 0x20001d3;
    public static final int OPCODE_GET_ATTACKED_EXPLICIT = 0x20001d4;
    public static final int OPCODE_GET_WEAPON_DRAWN = 0x20001d7;
    public static final int OPCODE_GET_WEAPON_DRAWN_EXPLICIT = 0x20001d8;
    public static final int OPCODE_GET_SPELL_READIED = 0x2000231;
    public static final int OPCODE_GET_SPELL_READIED_EXPLICIT = 0x2000232;
    public static final int OPCODE_GET_SPELL_EFFECTS = 0x20001db;
    public static final int OPCODE_GET_SPELL_EFFECTS_EXPLICIT = 0x20001dc;
    public static final int OPCODE_GET_CURRENT_TIME = 0x20001dd;
    public static final int OPCODE_SET_DELETE = 0x20001e5;
    public static final int OPCODE_SET_DELETE_EXPLICIT = 0x20001e6;
    public static final int OPCODE_GET_SQUARE_ROOT = 0x20001e7;
    public static final int OPCODE_FALL = 0x200020a;
    public static final int OPCODE_FALL_EXPLICIT = 0x200020b;
    public static final int OPCODE_GET_STANDING_PC = 0x200020c;
    public static final int OPCODE_GET_STANDING_PC_EXPLICIT = 0x200020d;
    public static final int OPCODE_GET_STANDING_ACTOR = 0x200020e;
    public static final int OPCODE_GET_STANDING_ACTOR_EXPLICIT = 0x200020f;
    public static final int OPCODE_GET_COLLIDING_PC = 0x2000250;
    public static final int OPCODE_GET_COLLIDING_PC_EXPLICIT = 0x2000251;
    public static final int OPCODE_GET_COLLIDING_ACTOR = 0x2000252;
    public static final int OPCODE_GET_COLLIDING_ACTOR_EXPLICIT = 0x2000253;
    public static final int OPCODE_HURT_STANDING_ACTOR = 0x2000254;
    public static final int OPCODE_HURT_STANDING_ACTOR_EXPLICIT = 0x2000255;
    public static final int OPCODE_HURT_COLLIDING_ACTOR = 0x2000256;
    public static final int OPCODE_HURT_COLLIDING_ACTOR_EXPLICIT = 0x2000257;
    public static final int OPCODE_GET_WIND_SPEED = 0x2000212;
    public static final int OPCODE_PLAY_BINK = 0x20001f7;
    public static final int OPCODE_GO_TO_JAIL = 0x2000235;
    public static final int OPCODE_PAY_FINE = 0x2000236;
    public static final int OPCODE_PAY_FINE_THIEF = 0x2000237;
    public static final int OPCODE_HIT_ON_ME = 0x2000213;
    public static final int OPCODE_HIT_ON_ME_EXPLICIT = 0x2000214;
    public static final int OPCODE_HIT_ATTEMPT_ON_ME = 0x20002f9;
    public static final int OPCODE_HIT_ATTEMPT_ON_ME_EXPLICIT = 0x20002fa;
    public static final int OPCODE_DISABLE_TELEPORTING = 0x2000215;
    public static final int OPCODE_ENABLE_TELEPORTING = 0x2000216;
    public static final int OPCODE_SHOW_VARS = 0x200021d;
    public static final int OPCODE_SHOW_VARS_EXPLICIT = 0x200021e;
    public static final int OPCODE_SHOW = 0x2000304;
    public static final int OPCODE_SHOW_EXPLICIT = 0x2000305;
    public static final int OPCODE_TOGGLE_GOD_MODE = 0x200021f;
    public static final int OPCODE_TOGGLE_SCRIPTS = 0x2000301;
    public static final int OPCODE_DISABLE_LEVITATION = 0x2000220;
    public static final int OPCODE_ENABLE_LEVITATION = 0x2000221;
    public static final int OPCODE_CAST = 0x2000227;
    public static final int OPCODE_CAST_EXPLICIT = 0x2000228;
    public static final int OPCODE_EXPLODE_SPELL = 0x2000229;
    public static final int OPCODE_EXPLODE_SPELL_EXPLICIT = 0x200022a;
    public static final int OPCODE_GET_PC_IN_JAIL = 0x200023e;
    public static final int OPCODE_GET_PC_TRAVELING = 0x200023f;
    public static final int OPCODE_ADD_TO_LEV_CREATURE = 0x20002fb;
    public static final int OPCODE_REMOVE_FROM_LEV_CREATURE = 0x20002fc;
    public static final int OPCODE_ADD_TO_LEV_ITEM = 0x20002fd;
    public static final int OPCODE_REMOVE_FROM_LEV_ITEM = 0x20002fe;
    public static final int OPCODE_SHOW_SCENE_GRAPH = 0x2002f;
    public static final int OPCODE_SHOW_SCENE_GRAPH_EXPLICIT = 0x20030;
    public static final int OPCODE_TOGGLE_BORDERS = 0x2000307;
    public static final int OPCODE_TOGGLE_NAV_MESH = 0x2000308;
    public static final int OPCODE_TOGGLE_ACTORS_PATHS = 0x2000309;
    public static final int OPCODE_SET_NAV_MESH_NUMBER_TO_RENDER = 0x200030a;
    public static final int OPCODE_REPAIRED_ON_ME = 0x200030c;
    public static final int OPCODE_REPAIRED_ON_ME_EXPLICIT = 0x200030d;
    public static final int OPCODE_TOGGLE_RECAST_MESH = 0x2000310;
    public static final int OPCODE_MENU_MODE = 0x2000311;
    public static final int OPCODE_RANDOM = 0x2000312;
    public static final int OPCODE_SCRIPT_RUNNING = 0x2000313;
    public static final int OPCODE_START_SCRIPT = 0x2000314;
    public static final int OPCODE_STOP_SCRIPT = 0x2000315;
    public static final int OPCODE_GET_SECONDS_PASSED = 0x2000316;
    public static final int OPCODE_ENABLE = 0x2000317;
    public static final int OPCODE_DISABLE = 0x2000318;
    public static final int OPCODE_GET_DISABLED = 0x2000319;
    public static final int OPCODE_ENABLE_EXPLICIT = 0x200031a;
    public static final int OPCODE_DISABLE_EXPLICIT = 0x200031b;
    public static final int OPCODE_GET_DISABLED_EXPLICIT = 0x200031c;
    public static final int OPCODE_START_SCRIPT_EXPLICIT = 0x200031d;
    public static final int OPCODE_HELP = 0x2000320;
    public static final int OPCODE_RELOAD_LUA = 0x2000321;
    public static final int OPCODE_TEST_MODELS = 0x2000325;

    // OpenMW apps/openmw/mwmechanics/drawstate.hpp DrawState @ f4bec41
    public static final int DRAW_STATE_NOTHING = 0;
    public static final int DRAW_STATE_WEAPON = 1;
    public static final int DRAW_STATE_SPELL = 2;

    /** One ESM::LevelledListBase::LevelItem row (miscextensions.cpp:126-129 @ f4bec41). */
    public static final class LevItem {
        public String itemId;
        public int level;

        public LevItem(String itemId, int level) {
            this.itemId = itemId;
            this.level = level;
        }
    }

    /** World/window/sound/script/mechanics/ESMStore services (no Java source yet). */
    public interface Callbacks {
        default String getPlayerId() {
            return "player";
        }

        // miscextensions.cpp:160: WindowManager::isGuiMode
        default boolean isGuiMode() {
            return false;
        }

        // miscextensions.cpp:175-176: Misc::Rng::rollDice(limit, world prng) in [0, limit)
        default int rollDice(int limit) {
            return 0;
        }

        // miscextensions.cpp:190,197,208,220,227: ESMStore Script::search + GlobalScripts
        // addScript/isRunning/removeScript. R()(runtime, false): "" target = empty ptr.
        default String searchPtr(String id) {
            return "";
        }

        default boolean scriptRecordExists(String name) {
            return false;
        }

        default void startGlobalScript(String name, String targetId) {
        }

        default boolean scriptRunning(String name) {
            return false;
        }

        default void stopGlobalScript(String name) {
        }

        // miscextensions.cpp:236: Environment::getFrameDuration
        default float getFrameDuration() {
            return 0f;
        }

        // miscextensions.cpp:247,277,288: World::enable/disable, RefData::isEnabled
        default void enableObject(String id) {
        }

        default void disableObject(String id) {
        }

        default boolean isEnabled(String id) {
            return false;
        }

        // miscextensions.cpp:263: World::searchPtr for explicit OpDisable ("" = empty)
        // miscextensions.cpp:267: RefId::toDebugString for the not-found error
        default String refIdToDebugString(String id) {
            return id;
        }

        default void logError(String message) {
        }

        default void logWarning(String message) {
        }

        // miscextensions.cpp:349: RefData::onActivate
        default boolean onActivate(String id) {
            return false;
        }

        // miscextensions.cpp:363-364: RefData::activateByScript / getContainerStore, then
        // InterpreterContext::executeActivation(ptr, getPlayer())
        default boolean activateByScript(String id) {
            return false;
        }

        default boolean hasContainerStore(String id) {
            return false;
        }

        default void executeActivation(String id) {
        }

        // miscextensions.cpp:376-395: CellRef lock level/lock, Door teleport test, activateDoor Idle
        default int getLockLevel(String id) {
            return 0;
        }

        default void lock(String id, int level) {
        }

        default boolean isDoor(String id) {
            return false;
        }

        default boolean doorHasTeleport(String id) {
            return false;
        }

        default void activateDoorIdle(String id) {
        }

        // miscextensions.cpp:406-407,595: CellRef::isLocked / unlock
        default boolean isLocked(String id) {
            return false;
        }

        default void unlock(String id) {
        }

        // miscextensions.cpp:416,428,440,462,1675,1687,1728: World::toggleRenderMode(mode)
        default boolean toggleRenderMode(String mode) {
            return false;
        }

        // miscextensions.cpp:476,488,503: WindowManager::fadeScreenIn/Out/To
        default void fadeScreenIn(float time) {
        }

        default void fadeScreenOut(float time) {
        }

        default void fadeScreenTo(int alpha, float time) {
        }

        // miscextensions.cpp:513,522,1279,1290,451: World toggles (new state)
        default boolean toggleWater() {
            return false;
        }

        default boolean toggleWorld() {
            return false;
        }

        default boolean toggleScripts() {
            return false;
        }

        default boolean toggleGodMode() {
            return false;
        }

        default boolean toggleBorders() {
            return false;
        }

        // miscextensions.cpp:542-552,561: World::isFirstPerson / togglePOV
        default boolean isFirstPerson() {
            return false;
        }

        default void togglePOV() {
        }

        // miscextensions.cpp:574: World::toggleVanityMode (true when the mode changed)
        default boolean toggleVanityMode() {
            return false;
        }

        // miscextensions.cpp:312,322,331,303: WindowManager sleep/video, player jumping
        default boolean getPlayerSleeping() {
            return false;
        }

        default boolean getPlayerJumping() {
            return false;
        }

        default void wakeUpPlayer() {
        }

        default void playVideo(String name, boolean allowSkipping) {
        }

        // miscextensions.cpp:1404-1408,1418-1419: the PayFine/PayFineThief player dances
        default void setPlayerBounty(int value) {
        }

        default void confiscateStolenItems() {
        }

        default void recordCrimeId() {
        }

        default void setPlayerDrawStateNothing() {
        }

        // miscextensions.cpp:1394,1428,1437: World jail/travel state
        default void goToJail() {
        }

        default boolean isPlayerInJail() {
            return false;
        }

        default boolean isPlayerTraveling() {
            return false;
        }

        // miscextensions.cpp:610,622,654,687,724,805,881: Class::isActor guards
        default boolean isActor(String id) {
            return false;
        }

        // miscextensions.cpp:618-622: MagicEffect::indexToRefId / effectGmstIdToRefId
        default String effectIndexToRefId(int index) {
            return String.valueOf(index);
        }

        default String effectGmstNameToRefId(String effectName) {
            return effectName;
        }

        // miscextensions.cpp:624-635: active spells carrying Flag_Remove for the effect key
        default boolean hasActiveRemovedEffect(String id, String effectKey) {
            return false;
        }

        // miscextensions.cpp:658-659: Creature::find (throws when missing); :661-668 the
        // add-one/unstack/setSoul/restack container dance for one gem.
        default void requireCreature(String creatureId) {
        }

        default void addSoulGem(String id, String gemId, String creatureId) {
        }

        // miscextensions.cpp:690-698: first container entry whose soul matches, removed once
        default void removeFirstSoulGem(String id, String soulId) {
        }

        // miscextensions.cpp:727-789: InventoryStore unequip-first drop dance, ground drops
        // (per-item for scripted remainders) and the down-sound. Amount checks stay in the opcode.
        default void dropItem(String id, String itemId, int amount) {
        }

        // miscextensions.cpp:810-818: drop first matching soul gem on the ground, then remove
        default void dropFirstSoulGem(String id, String soulId) {
        }

        // miscextensions.cpp:830: CreatureStats::getAttacked
        default boolean getAttacked(String id) {
            return false;
        }

        // miscextensions.cpp:842-855: hasInventoryStore/isBipedal/draw state/weapons shown.
        // weaponsShown is false when there is no animation, as in C++ (anim && ...).
        default boolean hasInventoryStore(String id) {
            return false;
        }

        default boolean isBipedal(String id) {
            return false;
        }

        default int getDrawState(String id) {
            return DRAW_STATE_NOTHING;
        }

        default boolean weaponsShown(String id) {
            return false;
        }

        // miscextensions.cpp:887-888: ActiveSpells::isSpellActive || isEnchantmentActive
        default boolean spellOrEnchantmentActive(String id, String spellId) {
            return false;
        }

        // miscextensions.cpp:897: World::getTimeStamp().getHour()
        default float getHour() {
            return 0f;
        }

        // miscextensions.cpp:912,914: World::deleteObject / undeleteObject
        default void deleteObject(String id) {
        }

        default void undeleteObject(String id) {
        }

        // miscextensions.cpp:949,960,971,982: World standing/colliding queries
        default boolean getPlayerStandingOn(String id) {
            return false;
        }

        default boolean getActorStandingOn(String id) {
            return false;
        }

        default boolean getPlayerCollidingWith(String id) {
            return false;
        }

        default boolean getActorCollidingWith(String id) {
            return false;
        }

        // miscextensions.cpp:996,1010: World::hurtStandingActors / hurtCollidingActors
        default void hurtStandingActors(String id, float healthDiffPerSecond) {
        }

        default void hurtCollidingActors(String id, float healthDiffPerSecond) {
        }

        // miscextensions.cpp:1019: World::getWindSpeed
        default float getWindSpeed() {
            return 0f;
        }

        // miscextensions.cpp:1034-1038,1053-1057: CreatureStats last-hit object (+clear on hit)
        default String getLastHitObject(String id) {
            return "";
        }

        default void clearLastHitObject(String id) {
        }

        default String getLastHitAttemptObject(String id) {
            return "";
        }

        default void clearLastHitAttemptObject(String id) {
        }

        // miscextensions.cpp:1068,1079: World::enableTeleporting / enableLevitation
        default void enableTeleporting(boolean enable) {
        }

        default void enableLevitation(boolean enable) {
        }

        // miscextensions.cpp:1151-1173,1184-1209,1219-1254: Show/ShowVars script+locals and
        // global-script enumeration. World::getGlobalVariableType for the type chars.
        default String scriptOf(String id) {
            return "";
        }

        default String refIdOf(String id) {
            return id;
        }

        default Locals.Declarations declarationsFor(String scriptId) {
            return new Locals.Declarations();
        }

        default Locals memberLocalsOf(String id) {
            return new Locals();
        }

        default char getGlobalVariableType(String name) {
            return '\0';
        }

        default List<String> getGlobalScriptIds() {
            return List.of();
        }

        default boolean isGlobalScriptRunning(String scriptId) {
            return false;
        }

        default Locals globalScriptLocals(String scriptId) {
            return new Locals();
        }

        // miscextensions.cpp:1310,1357: ESMStore Spell::search ("" = not found, else spell id);
        // :1318-1331,1365-1378 the player/actor cast branches; :1334-1342,1381-1384 the
        // non-actor CastSpell branches (searchPtr target empty returns in C++).
        default String findSpell(String spellId) {
            return "";
        }

        default boolean isPlayer(String id) {
            return false;
        }

        default void setSelectedSpell(String spellId) {
        }

        default boolean isCastingSpell(String id) {
            return false;
        }

        default void stackCastPackage(String id, String targetId, String spellId) {
        }

        default void castSpellOn(String id, String targetId, String spellId) {
        }

        default void castSpellOnSelf(String id, String spellId) {
        }

        // miscextensions.cpp:1449-1563: the BetaComment report text (scene/texture/content-file
        // traversal) for the resolved reference plus the popped notes, in pop order.
        default String betaComment(String id, List<String> notes) {
            return "";
        }

        // miscextensions.cpp:1579-1582,1598-1601: ESMStore lev-list find (throws when missing)
        // on a copy, then overrideRecord with the mutated copy.
        default List<LevItem> findLevList(String levId, boolean creature) {
            return new ArrayList<>();
        }

        default void overrideLevList(String levId, boolean creature, List<LevItem> list) {
        }

        // miscextensions.cpp:1664: World::exportSceneGraph (returned file name)
        default String exportSceneGraph(String id) {
            return "";
        }

        // miscextensions.cpp:1707: World::setNavMeshNumberToRender
        default void setNavMeshNumberToRender(int navMeshNumber) {
        }

        // miscextensions.cpp:1740-1745: WindowManager::getVersionDescription + extensions list
        default String getVersionDescription() {
            return "";
        }

        default List<String> listKeywords() {
            return List.of();
        }

        // miscextensions.cpp:1754: LuaManager::reloadAllScripts
        default void reloadLuaScripts() {
        }

        // miscextensions.cpp:1784-1807: TestModels scene-manager dance over the 18 record
        // types; returns the attempted-load count.
        default int testModelLoading() {
            return 0;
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

    private MiscExtensions() {
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:118-130 @ f4bec41
    public static void addToLevList(List<LevItem> list, String itemId, int level) {
        for (LevItem levelItem : list) {
            if (levelItem.level == level && itemId.equalsIgnoreCase(levelItem.itemId)) {
                return;
            }
        }
        list.add(new LevItem(itemId, level));
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:132-147 @ f4bec41
    public static void removeFromLevList(List<LevItem> list, String itemId, int level) {
        // level of -1 removes all items with that itemId
        Iterator<LevItem> it = list.iterator();
        while (it.hasNext()) {
            LevItem item = it.next();
            if (level != -1 && item.level != level) {
                continue;
            }
            if (itemId.equalsIgnoreCase(item.itemId)) {
                it.remove();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:155-162 @ f4bec41
    public static final class OpMenuMode implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpMenuMode(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.isGuiMode() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:164-178 @ f4bec41
    public static final class OpRandom implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpRandom(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int limit = runtime.get(0).intValue;
            runtime.pop();
            if (limit < 0) {
                throw new RuntimeException("random: argument out of range (Don't be so negative!)");
            }
            runtime.push((float) callbacks.rollDice(limit)); // [0, limit)
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:180-199 @ f4bec41
    public static final class OpStartScript implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpStartScript(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String target = optionalTarget(runtime, explicit, callbacks);
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.scriptRecordExists(name)) {
                runtime.getContext().report(
                    "Failed to start global script '" + name + "': script record not found");
                return;
            }
            callbacks.startGlobalScript(name, target);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:201-210 @ f4bec41
    public static final class OpScriptRunning implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpScriptRunning(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            runtime.push(callbacks.scriptRunning(name) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:212-229 @ f4bec41
    public static final class OpStopScript implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpStopScript(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.scriptRecordExists(name)) {
                runtime.getContext().report(
                    "Failed to stop global script '" + name + "': script record not found");
                return;
            }
            callbacks.stopGlobalScript(name);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:231-238 @ f4bec41
    public static final class OpGetSecondsPassed implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetSecondsPassed(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getFrameDuration());
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:240-249 @ f4bec41
    public static final class OpEnable implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpEnable(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            callbacks.enableObject(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:251-279 @ f4bec41
    public static final class OpDisable implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpDisable(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr;
            if (explicit) {
                String name = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
                String found = callbacks.searchPtr(name);
                ptr = found == null ? "" : found;
                // We don't normally want to let this go, but some mods insist on trying this
                if (ptr.isEmpty()) {
                    String error = "Failed to find an instance of object " + callbacks.refIdToDebugString(name);
                    runtime.getContext().report(error);
                    callbacks.logError(error);
                    return;
                }
            } else {
                ptr = target(runtime, false);
            }
            callbacks.disableObject(ptr);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:281-290 @ f4bec41
    public static final class OpGetDisabled implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetDisabled(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(!callbacks.isEnabled(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:292-305 @ f4bec41
    public static final class OpPlayBink implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPlayBink(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String name = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            boolean allowSkipping = runtime.get(0).intValue != 0;
            runtime.pop();
            callbacks.playVideo(name, allowSkipping);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:307-314 @ f4bec41
    public static final class OpGetPcSleep implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcSleep(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getPlayerSleeping() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:316-324 @ f4bec41
    public static final class OpGetPcJumping implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcJumping(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getPlayerJumping() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:326-333 @ f4bec41
    public static final class OpWakeUpPc implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpWakeUpPc(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.wakeUpPlayer();
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:335-339 @ f4bec41
    public static final class OpXBox implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:341-351 @ f4bec41
    public static final class OpOnActivate implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpOnActivate(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.onActivate(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:353-366 @ f4bec41
    public static final class OpActivate implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpActivate(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.activateByScript(ptr) || callbacks.hasContainerStore(ptr)) {
                callbacks.executeActivation(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:368-397 @ f4bec41
    public static final class OpLock implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpLock(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            int lockLevel = callbacks.getLockLevel(ptr);
            if (lockLevel == 0) { // no lock level was ever set, set to 100 as default
                lockLevel = 100;
            }
            if (arg0 == 1) {
                lockLevel = runtime.get(0).intValue;
                runtime.pop();
            }
            callbacks.lock(ptr, lockLevel);
            // Instantly reset door to closed state
            // This is done when using Lock in scripts, but not when using Lock spells.
            if (callbacks.isDoor(ptr) && !callbacks.doorHasTeleport(ptr)) {
                callbacks.activateDoorIdle(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:399-409 @ f4bec41
    public static final class OpUnlock implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpUnlock(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (callbacks.isLocked(ptr)) {
                callbacks.unlock(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:411-421 @ f4bec41
    public static final class OpToggleCollisionDebug implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleCollisionDebug(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("CollisionDebug");
            runtime.getContext().report(
                enabled ? "Collision Mesh Rendering -> On" : "Collision Mesh Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:423-433 @ f4bec41 (same Render_CollisionDebug)
    public static final class OpToggleCollisionBoxes implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleCollisionBoxes(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("CollisionDebug");
            runtime.getContext().report(
                enabled ? "Collision Mesh Rendering -> On" : "Collision Mesh Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:435-444 @ f4bec41
    public static final class OpToggleWireframe implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleWireframe(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("Wireframe");
            runtime.getContext().report(enabled ? "Wireframe Rendering -> On" : "Wireframe Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:446-455 @ f4bec41
    public static final class OpToggleBorders implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleBorders(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleBorders();
            runtime.getContext().report(enabled ? "Border Rendering -> On" : "Border Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:457-466 @ f4bec41
    public static final class OpTogglePathgrid implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTogglePathgrid(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("Pathgrid");
            runtime.getContext().report(
                enabled ? "Path Grid rendering -> On" : "Path Grid Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:468-478 @ f4bec41
    public static final class OpFadeIn implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFadeIn(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float time = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.fadeScreenIn(time);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:480-490 @ f4bec41
    public static final class OpFadeOut implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFadeOut(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float time = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.fadeScreenOut(time);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:492-505 @ f4bec41
    public static final class OpFadeTo implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpFadeTo(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            float alpha = runtime.get(0).floatValue;
            runtime.pop();
            float time = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.fadeScreenTo((int) alpha, time);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:507-515 @ f4bec41
    public static final class OpToggleWater implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleWater(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.getContext().report(
                callbacks.toggleWater() ? "Water -> On" : "Water -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:517-525 @ f4bec41
    public static final class OpToggleWorld implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleWorld(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.getContext().report(
                callbacks.toggleWorld() ? "World -> On" : "World -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:527-535 @ f4bec41
    public static final class OpDontSaveObject implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            // We are ignoring the DontSaveObject statement for now. Probably not worth
            // bothering with. The incompatibility we are creating should be marginal at most.
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:537-545 @ f4bec41
    public static final class OpPcForce1stPerson implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPcForce1stPerson(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (!callbacks.isFirstPerson()) {
                callbacks.togglePOV();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:547-554 @ f4bec41
    public static final class OpPcForce3rdPerson implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPcForce3rdPerson(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (callbacks.isFirstPerson()) {
                callbacks.togglePOV();
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:556-563 @ f4bec41
    public static final class OpPcGet3rdPerson implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPcGet3rdPerson(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(!callbacks.isFirstPerson() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:565-585 @ f4bec41
    public static final class OpToggleVanityMode implements MwOpcode.Opcode0 {
        private static boolean sActivate = true;
        private final Callbacks callbacks;

        public OpToggleVanityMode(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            if (callbacks.toggleVanityMode()) {
                runtime.getContext().report(sActivate ? "Vanity Mode -> On" : "Vanity Mode -> Off");
                sActivate = !sActivate;
            } else {
                runtime.getContext().report("Vanity Mode -> No");
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:587-597 @ f4bec41
    public static final class OpGetLocked implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetLocked(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.isLocked(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:599-638 @ f4bec41
    public static final class OpGetEffect implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetEffect(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String effectName = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                runtime.push(0);
                return;
            }
            String key;
            Long numeric = null;
            try {
                numeric = Long.parseLong(effectName);
            } catch (NumberFormatException ignored) {
                numeric = null;
            }
            if (numeric != null && numeric >= 0 && numeric <= 32767) {
                key = callbacks.effectIndexToRefId(numeric.intValue());
            } else {
                key = callbacks.effectGmstNameToRefId(effectName);
            }
            runtime.push(callbacks.hasActiveRemovedEffect(ptr, key) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:640-670 @ f4bec41
    public static final class OpAddSoulGem implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpAddSoulGem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String creature = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String gem = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.requireCreature(creature);
            callbacks.addSoulGem(ptr, gem, creature);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:672-700 @ f4bec41
    public static final class OpRemoveSoulGem implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRemoveSoulGem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            String soul = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            // throw away additional arguments
            for (int i = 0; i < arg0; i++) {
                runtime.pop();
            }
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.removeFirstSoulGem(ptr, soul);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:702-791 @ f4bec41
    public static final class OpDrop implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpDrop(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String item = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int amount = runtime.get(0).intValue;
            runtime.pop();
            if (amount < 0) {
                throw new RuntimeException("amount must be non-negative");
            }
            // no-op
            if (amount == 0) {
                return;
            }
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.dropItem(ptr, item, amount);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:793-820 @ f4bec41
    public static final class OpDropSoulGem implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpDropSoulGem(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String soul = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                return;
            }
            callbacks.dropFirstSoulGem(ptr, soul);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:822-832 @ f4bec41
    public static final class OpGetAttacked implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetAttacked(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getAttacked(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:834-857 @ f4bec41
    public static final class OpGetWeaponDrawn implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetWeaponDrawn(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            if (!callbacks.hasInventoryStore(ptr) && !callbacks.isBipedal(ptr)) {
                runtime.push(0);
                return;
            }
            if (callbacks.getDrawState(ptr) != DRAW_STATE_WEAPON) {
                runtime.push(0);
                return;
            }
            runtime.push(callbacks.weaponsShown(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:859-869 @ f4bec41
    public static final class OpGetSpellReadied implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetSpellReadied(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getDrawState(ptr) == DRAW_STATE_SPELL ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:871-890 @ f4bec41
    public static final class OpGetSpellEffects implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetSpellEffects(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            if (!callbacks.isActor(ptr)) {
                runtime.push(0);
                return;
            }
            runtime.push(callbacks.spellOrEnchantmentActive(ptr, id) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:892-899 @ f4bec41
    public static final class OpGetCurrentTime implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetCurrentTime(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getHour());
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:901-918 @ f4bec41
    public static final class OpSetDelete implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpSetDelete(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            int parameter = runtime.get(0).intValue;
            runtime.pop();
            if (parameter == 1) {
                callbacks.deleteObject(ptr);
            } else if (parameter == 0) {
                callbacks.undeleteObject(ptr);
            } else {
                throw new RuntimeException("SetDelete: unexpected parameter");
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:920-933 @ f4bec41
    public static final class OpGetSquareRoot implements MwOpcode.Opcode0 {
        @Override
        public void execute(MwRuntime runtime) {
            float param = runtime.get(0).floatValue;
            runtime.pop();
            if (param < 0) {
                throw new RuntimeException("square root of negative number (we aren't that imaginary)");
            }
            runtime.push((float) Math.sqrt(param));
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:935-940 @ f4bec41 (empty body: no target pop)
    public static final class OpFall implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpFall(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:942-951 @ f4bec41
    public static final class OpGetStandingPc implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetStandingPc(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getPlayerStandingOn(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:953-962 @ f4bec41
    public static final class OpGetStandingActor implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetStandingActor(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getActorStandingOn(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:964-973 @ f4bec41
    public static final class OpGetCollidingPc implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetCollidingPc(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getPlayerCollidingWith(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:975-984 @ f4bec41
    public static final class OpGetCollidingActor implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpGetCollidingActor(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            runtime.push(callbacks.getActorCollidingWith(ptr) ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:986-998 @ f4bec41
    public static final class OpHurtStandingActor implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHurtStandingActor(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float healthDiffPerSecond = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.hurtStandingActors(ptr, healthDiffPerSecond);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1000-1012 @ f4bec41
    public static final class OpHurtCollidingActor implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHurtCollidingActor(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            float healthDiffPerSecond = runtime.get(0).floatValue;
            runtime.pop();
            callbacks.hurtCollidingActors(ptr, healthDiffPerSecond);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1014-1021 @ f4bec41
    public static final class OpGetWindSpeed implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetWindSpeed(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.getWindSpeed());
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1023-1040 @ f4bec41
    public static final class OpHitOnMe implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHitOnMe(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String objectID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            boolean hit = objectID.equalsIgnoreCase(callbacks.getLastHitObject(ptr));
            runtime.push(hit ? 1 : 0);
            if (hit) {
                callbacks.clearLastHitObject(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1042-1059 @ f4bec41
    public static final class OpHitAttemptOnMe implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpHitAttemptOnMe(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String objectID = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            boolean hit = objectID.equalsIgnoreCase(callbacks.getLastHitAttemptObject(ptr));
            runtime.push(hit ? 1 : 0);
            if (hit) {
                callbacks.clearLastHitAttemptObject(ptr);
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1061-1070 @ f4bec41
    public static final class OpEnableTeleporting implements MwOpcode.Opcode0 {
        private final boolean enable;
        private final Callbacks callbacks;

        public OpEnableTeleporting(boolean enable, Callbacks callbacks) {
            this.enable = enable;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.enableTeleporting(enable);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1072-1081 @ f4bec41
    public static final class OpEnableLevitation implements MwOpcode.Opcode0 {
        private final boolean enable;
        private final Callbacks callbacks;

        public OpEnableLevitation(boolean enable, Callbacks callbacks) {
            this.enable = enable;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.enableLevitation(enable);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1083-1142 @ f4bec41
    // Floats format with String.valueOf here; C++ uses default ostream formatting.
    public static final class OpShow implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpShow(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = optionalTarget(runtime, explicit, callbacks);
            String var = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            StringBuilder output = new StringBuilder();
            if (!ptr.isEmpty()) {
                // The script literal is read but, as in C++, not popped.
                String script = runtime.getStringLiteral(runtime.get(0).intValue);
                if (!script.isEmpty()) {
                    char type = callbacks.declarationsFor(script).getType(var);
                    String refId = callbacks.refIdOf(ptr);
                    if (refId.indexOf(' ') != -1) {
                        refId = '"' + refId + '"';
                    }
                    switch (type) {
                        case 'l':
                        case 's':
                            output.append(refId).append('.').append(var).append(" = ")
                                .append(callbacks.memberLocalsOf(ptr).getIntVar(script, var));
                            break;
                        case 'f':
                            output.append(refId).append('.').append(var).append(" = ")
                                .append(callbacks.memberLocalsOf(ptr).getFloatVar(script, var));
                            break;
                        default:
                            break;
                    }
                }
            }
            if (output.length() == 0) {
                char type = callbacks.getGlobalVariableType(var);
                switch (type) {
                    case 's':
                        output.append(var).append(" = ").append(runtime.getContext().getGlobalShort(var));
                        break;
                    case 'l':
                        output.append(var).append(" = ").append(runtime.getContext().getGlobalLong(var));
                        break;
                    case 'f':
                        output.append(var).append(" = ").append(runtime.getContext().getGlobalFloat(var));
                        break;
                    default:
                        output.append("unknown variable");
                        break;
                }
            }
            runtime.getContext().report(output.toString());
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1144-1272 @ f4bec41
    public static final class OpShowVars implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpShowVars(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        private void printLocalVars(MwRuntime runtime, String ptr) {
            StringBuilder str = new StringBuilder();
            String script = callbacks.scriptOf(ptr);
            if (script.isEmpty()) {
                str.append(callbacks.refIdOf(ptr)).append(" does not have a script.");
            } else {
                str.append("Local variables for ").append(callbacks.refIdOf(ptr));
                Locals locals = callbacks.memberLocalsOf(ptr);
                Locals.Declarations complocals = callbacks.declarationsFor(script);
                appendVariables(str, "", complocals.get('s'), shortsOf(locals), "short");
                appendVariables(str, "", complocals.get('l'), locals.mLongs, "long");
                appendVariables(str, "", complocals.get('f'), locals.mFloats, "float");
            }
            runtime.getContext().report(str.toString());
        }

        private void printGlobalVars(MwRuntime runtime) {
            StringBuilder str = new StringBuilder();
            str.append("Global Variables:");
            MwContext context = runtime.getContext();
            List<String> names = new ArrayList<>(context.getGlobals());
            // std::sort with Misc::StringUtils::ciLess (algorithm.hpp) @ f4bec41
            names.sort((a, b) -> {
                int cmp = ciCompare(a, b);
                return cmp != 0 ? cmp : a.compareTo(b);
            });
            for (String name : names) {
                str.append("\n ").append(name).append(" = ");
                switch (callbacks.getGlobalVariableType(name)) {
                    case 's':
                        str.append(context.getGlobalShort(name)).append(" (short)");
                        break;
                    case 'l':
                        str.append(context.getGlobalLong(name)).append(" (long)");
                        break;
                    case 'f':
                        str.append(context.getGlobalFloat(name)).append(" (float)");
                        break;
                    default:
                        str.append("<unknown type>");
                        break;
                }
            }
            context.report(str.toString());
        }

        private void printGlobalScriptsVars(MwRuntime runtime) {
            StringBuilder str = new StringBuilder();
            str.append("\nGlobal Scripts:");
            // std::map<RefId, ...> iteration order (ref-id order), dormant scripts skipped
            List<String> scriptIds = new ArrayList<>(callbacks.getGlobalScriptIds());
            scriptIds.sort((a, b) -> {
                int cmp = ciCompare(a, b);
                return cmp != 0 ? cmp : a.compareTo(b);
            });
            for (String refId : scriptIds) {
                // Skip dormant global scripts
                if (!callbacks.isGlobalScriptRunning(refId)) {
                    continue;
                }
                String scptName = refId;
                Locals.Declarations complocals = callbacks.declarationsFor(refId);
                Locals locals = callbacks.globalScriptLocals(refId);
                if (locals.isEmpty()) {
                    str.append("\n No variables in script ").append(scptName);
                } else {
                    appendVariables(str, scptName + "->", complocals.get('s'), shortsOf(locals), "short");
                    appendVariables(str, scptName + "->", complocals.get('l'), locals.mLongs, "long");
                    appendVariables(str, scptName + "->", complocals.get('f'), locals.mFloats, "float");
                }
            }
            runtime.getContext().report(str.toString());
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = optionalTarget(runtime, explicit, callbacks);
            if (!ptr.isEmpty()) {
                printLocalVars(runtime, ptr);
            } else {
                // No reference, no problem.
                printGlobalVars(runtime);
                printGlobalScriptsVars(runtime);
            }
        }
    }

    private static int[] shortsOf(Locals locals) {
        int[] values = new int[locals.mShorts.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = locals.mShorts[i];
        }
        return values;
    }

    private static void appendVariables(StringBuilder str, String prefix, List<String> names, int[] values,
                                        String type) {
        int size = Math.min(names.size(), values.length);
        for (int i = 0; i < size; i++) {
            str.append("\n  ").append(prefix).append(names.get(i)).append(" = ").append(values[i])
                .append(" (").append(type).append(")");
        }
    }

    private static void appendVariables(StringBuilder str, String prefix, List<String> names, float[] values,
                                        String type) {
        int size = Math.min(names.size(), values.length);
        for (int i = 0; i < size; i++) {
            str.append("\n  ").append(prefix).append(names.get(i)).append(" = ").append(values[i])
                .append(" (").append(type).append(")");
        }
    }

    // Misc::StringUtils::ciLess entry comparison (algorithm.hpp) @ f4bec41, ASCII lowering.
    private static int ciCompare(String a, String b) {
        int min = Math.min(a.length(), b.length());
        for (int i = 0; i < min; i++) {
            char ca = ciChar(a.charAt(i));
            char cb = ciChar(b.charAt(i));
            if (ca != cb) {
                return ca - cb;
            }
        }
        return a.length() - b.length();
    }

    private static char ciChar(char c) {
        return (char) (c >= 'A' && c <= 'Z' ? c + ('a' - 'A') : c);
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1274-1283 @ f4bec41
    public static final class OpToggleScripts implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleScripts(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleScripts();
            runtime.getContext().report(enabled ? "Scripts -> On" : "Scripts -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1285-1294 @ f4bec41
    public static final class OpToggleGodMode implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleGodMode(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleGodMode();
            runtime.getContext().report(enabled ? "God Mode -> On" : "God Mode -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1296-1344 @ f4bec41
    public static final class OpCast implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpCast(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String spellId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String targetId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String spell = callbacks.findSpell(spellId);
            if (spell.isEmpty()) {
                runtime.getContext().report(
                    "spellcasting failed: cannot find spell \"" + spellId + "\"");
                return;
            }
            if (callbacks.isPlayer(ptr)) {
                callbacks.setSelectedSpell(spell);
                return;
            }
            if (callbacks.isActor(ptr)) {
                if (!callbacks.isCastingSpell(ptr)) {
                    callbacks.stackCastPackage(ptr, targetId, spell);
                }
                return;
            }
            String targetPtr = callbacks.searchPtr(targetId);
            if (targetPtr.isEmpty()) {
                return;
            }
            callbacks.castSpellOn(ptr, targetPtr, spell);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1346-1386 @ f4bec41
    public static final class OpExplodeSpell implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpExplodeSpell(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String ptr = target(runtime, explicit);
            String spellId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String spell = callbacks.findSpell(spellId);
            if (spell.isEmpty()) {
                runtime.getContext().report(
                    "spellcasting failed: cannot find spell \"" + spellId + "\"");
                return;
            }
            if (callbacks.isPlayer(ptr)) {
                callbacks.setSelectedSpell(spell);
                return;
            }
            if (callbacks.isActor(ptr)) {
                if (!callbacks.isCastingSpell(ptr)) {
                    callbacks.stackCastPackage(ptr, ptr, spell);
                }
                return;
            }
            callbacks.castSpellOnSelf(ptr, spell);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1388-1396 @ f4bec41
    public static final class OpGoToJail implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGoToJail(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.goToJail();
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1398-1410 @ f4bec41
    public static final class OpPayFine implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPayFine(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.setPlayerBounty(0);
            callbacks.confiscateStolenItems();
            callbacks.recordCrimeId();
            callbacks.setPlayerDrawStateNothing();
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1412-1421 @ f4bec41
    public static final class OpPayFineThief implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpPayFineThief(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.setPlayerBounty(0);
            callbacks.recordCrimeId();
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1423-1430 @ f4bec41
    public static final class OpGetPcInJail implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcInJail(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.isPlayerInJail() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1432-1439 @ f4bec41
    public static final class OpGetPcTraveling implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpGetPcTraveling(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            runtime.push(callbacks.isPlayerTraveling() ? 1 : 0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1441-1565 @ f4bec41
    // Report-text assembly (content files, textures, scene traversal) sits behind
    // Callbacks.betaComment; the note popping/reporting stays literal here.
    public static final class OpBetaComment implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpBetaComment(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = target(runtime, explicit);
            List<String> notes = new ArrayList<>();
            int remaining = arg0;
            while (remaining > 0) {
                String note = runtime.getStringLiteral(runtime.get(0).intValue);
                runtime.pop();
                if (!note.isEmpty()) {
                    notes.add(note);
                }
                remaining--;
            }
            String msg = callbacks.betaComment(ptr, notes);
            callbacks.logWarning("\n" + msg);
            runtime.getContext().report(msg);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1567-1584 @ f4bec41
    public static final class OpAddToLevCreature implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpAddToLevCreature(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String levId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String creatureId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int level = runtime.get(0).intValue;
            runtime.pop();
            List<LevItem> listCopy = new ArrayList<>(callbacks.findLevList(levId, true));
            addToLevList(listCopy, creatureId, level & 0xffff);
            callbacks.overrideLevList(levId, true, listCopy);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1586-1603 @ f4bec41
    public static final class OpRemoveFromLevCreature implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpRemoveFromLevCreature(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String levId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String creatureId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int level = runtime.get(0).intValue;
            runtime.pop();
            List<LevItem> listCopy = new ArrayList<>(callbacks.findLevList(levId, true));
            removeFromLevList(listCopy, creatureId, level);
            callbacks.overrideLevList(levId, true, listCopy);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1605-1622 @ f4bec41
    public static final class OpAddToLevItem implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpAddToLevItem(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String levId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String itemId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int level = runtime.get(0).intValue;
            runtime.pop();
            List<LevItem> listCopy = new ArrayList<>(callbacks.findLevList(levId, false));
            addToLevList(listCopy, itemId, level & 0xffff);
            callbacks.overrideLevList(levId, false, listCopy);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1624-1641 @ f4bec41
    public static final class OpRemoveFromLevItem implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpRemoveFromLevItem(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            String levId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String itemId = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            int level = runtime.get(0).intValue;
            runtime.pop();
            List<LevItem> listCopy = new ArrayList<>(callbacks.findLevList(levId, false));
            removeFromLevList(listCopy, itemId, level);
            callbacks.overrideLevList(levId, false, listCopy);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1643-1668 @ f4bec41
    public static final class OpShowSceneGraph implements MwOpcode.Opcode1 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpShowSceneGraph(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime, int arg0) {
            String ptr = optionalTarget(runtime, explicit, callbacks);
            int confirmed = 0;
            if (arg0 == 1) {
                confirmed = runtime.get(0).intValue;
                runtime.pop();
            }
            if (ptr.isEmpty() && confirmed == 0) {
                runtime.getContext().report(
                    "Exporting the entire scene graph will result in a large file. Confirm this action using "
                        + "'showscenegraph 1' or select an object instead.");
            } else {
                String filename = callbacks.exportSceneGraph(ptr);
                runtime.getContext().report("Wrote '" + filename + "'");
            }
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1670-1680 @ f4bec41
    public static final class OpToggleNavMesh implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleNavMesh(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("NavMesh");
            runtime.getContext().report(
                enabled ? "Navigation Mesh Rendering -> On" : "Navigation Mesh Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1682-1691 @ f4bec41
    public static final class OpToggleActorsPaths implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleActorsPaths(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("ActorsPaths");
            runtime.getContext().report(enabled ? "Agents Paths Rendering -> On" : "Agents Paths Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1693-1710 @ f4bec41
    public static final class OpSetNavMeshNumberToRender implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpSetNavMeshNumberToRender(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int navMeshNumber = runtime.get(0).intValue;
            runtime.pop();
            if (navMeshNumber < 0) {
                runtime.getContext().report("Invalid navmesh number: use not less than zero values");
                return;
            }
            callbacks.setNavMeshNumberToRender(navMeshNumber);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1712-1721 @ f4bec41 (deliberate no-op, no pop)
    public static final class OpRepairedOnMe implements MwOpcode.Opcode0 {
        private final boolean explicit;
        private final Callbacks callbacks;

        public OpRepairedOnMe(boolean explicit, Callbacks callbacks) {
            this.explicit = explicit;
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            // Broken in vanilla and deliberately no-op.
            runtime.push(0);
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1723-1732 @ f4bec41
    public static final class OpToggleRecastMesh implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpToggleRecastMesh(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            boolean enabled = callbacks.toggleRenderMode("RecastMesh");
            runtime.getContext().report(enabled ? "Recast Mesh Rendering -> On" : "Recast Mesh Rendering -> Off");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1734-1747 @ f4bec41
    public static final class OpHelp implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpHelp(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            StringBuilder message = new StringBuilder();
            message.append(callbacks.getVersionDescription()).append("\n\n");
            for (String command : callbacks.listKeywords()) {
                message.append(command).append("\n");
            }
            runtime.getContext().report(message.toString());
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1749-1757 @ f4bec41
    public static final class OpReloadLua implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpReloadLua(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            callbacks.reloadLuaScripts();
            runtime.getContext().report("All Lua scripts are reloaded");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1759-1812 @ f4bec41
    // The 18-record-type model-loading walk sits behind Callbacks.testModelLoading.
    public static final class OpTestModels implements MwOpcode.Opcode0 {
        private final Callbacks callbacks;

        public OpTestModels(Callbacks callbacks) {
            this.callbacks = callbacks;
        }

        @Override
        public void execute(MwRuntime runtime) {
            int count = callbacks.testModelLoading();
            runtime.getContext().report(
                "Attempted to load models for " + count + " objects. Check the log for details.");
        }
    }

    // OpenMW apps/openmw/mwscript/miscextensions.cpp:1814-1940 @ f4bec41
    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3, Callbacks callbacks) {
        put5(segment5, OPCODE_MENU_MODE, new OpMenuMode(callbacks));
        put5(segment5, OPCODE_RANDOM, new OpRandom(callbacks));
        put5(segment5, OPCODE_SCRIPT_RUNNING, new OpScriptRunning(callbacks));
        put5(segment5, OPCODE_START_SCRIPT, new OpStartScript(false, callbacks));
        put5(segment5, OPCODE_START_SCRIPT_EXPLICIT, new OpStartScript(true, callbacks));
        put5(segment5, OPCODE_STOP_SCRIPT, new OpStopScript(callbacks));
        put5(segment5, OPCODE_GET_SECONDS_PASSED, new OpGetSecondsPassed(callbacks));
        put5(segment5, OPCODE_ENABLE, new OpEnable(false, callbacks));
        put5(segment5, OPCODE_ENABLE_EXPLICIT, new OpEnable(true, callbacks));
        put5(segment5, OPCODE_DISABLE, new OpDisable(false, callbacks));
        put5(segment5, OPCODE_DISABLE_EXPLICIT, new OpDisable(true, callbacks));
        put5(segment5, OPCODE_GET_DISABLED, new OpGetDisabled(false, callbacks));
        put5(segment5, OPCODE_GET_DISABLED_EXPLICIT, new OpGetDisabled(true, callbacks));
        put5(segment5, OPCODE_XBOX, new OpXBox());
        put5(segment5, OPCODE_ON_ACTIVATE, new OpOnActivate(false, callbacks));
        put5(segment5, OPCODE_ON_ACTIVATE_EXPLICIT, new OpOnActivate(true, callbacks));
        put5(segment5, OPCODE_ACTIVATE, new OpActivate(false, callbacks));
        put5(segment5, OPCODE_ACTIVATE_EXPLICIT, new OpActivate(true, callbacks));
        put3(segment3, OPCODE_LOCK, new OpLock(false, callbacks));
        put3(segment3, OPCODE_LOCK_EXPLICIT, new OpLock(true, callbacks));
        put5(segment5, OPCODE_UNLOCK, new OpUnlock(false, callbacks));
        put5(segment5, OPCODE_UNLOCK_EXPLICIT, new OpUnlock(true, callbacks));
        put5(segment5, OPCODE_TOGGLE_COLLISION_DEBUG, new OpToggleCollisionDebug(callbacks));
        put5(segment5, OPCODE_TOGGLE_COLLISION_BOXES, new OpToggleCollisionBoxes(callbacks));
        put5(segment5, OPCODE_TOGGLE_WIREFRAME, new OpToggleWireframe(callbacks));
        put5(segment5, OPCODE_FADE_IN, new OpFadeIn(callbacks));
        put5(segment5, OPCODE_FADE_OUT, new OpFadeOut(callbacks));
        put5(segment5, OPCODE_FADE_TO, new OpFadeTo(callbacks));
        put5(segment5, OPCODE_TOGGLE_PATHGRID, new OpTogglePathgrid(callbacks));
        put5(segment5, OPCODE_TOGGLE_WATER, new OpToggleWater(callbacks));
        put5(segment5, OPCODE_TOGGLE_WORLD, new OpToggleWorld(callbacks));
        put5(segment5, OPCODE_DONTSAVE_OBJECT, new OpDontSaveObject());
        put5(segment5, OPCODE_PC_FORCE_1ST_PERSON, new OpPcForce1stPerson(callbacks));
        put5(segment5, OPCODE_PC_FORCE_3RD_PERSON, new OpPcForce3rdPerson(callbacks));
        put5(segment5, OPCODE_PC_GET_3RD_PERSON, new OpPcGet3rdPerson(callbacks));
        put5(segment5, OPCODE_TOGGLE_VANITY_MODE, new OpToggleVanityMode(callbacks));
        put5(segment5, OPCODE_GET_PC_SLEEP, new OpGetPcSleep(callbacks));
        put5(segment5, OPCODE_GET_PC_JUMPING, new OpGetPcJumping(callbacks));
        put5(segment5, OPCODE_WAKE_UP_PC, new OpWakeUpPc(callbacks));
        put5(segment5, OPCODE_PLAY_BINK, new OpPlayBink(callbacks));
        put5(segment5, OPCODE_PAY_FINE, new OpPayFine(callbacks));
        put5(segment5, OPCODE_PAY_FINE_THIEF, new OpPayFineThief(callbacks));
        put5(segment5, OPCODE_GO_TO_JAIL, new OpGoToJail(callbacks));
        put5(segment5, OPCODE_GET_LOCKED, new OpGetLocked(false, callbacks));
        put5(segment5, OPCODE_GET_LOCKED_EXPLICIT, new OpGetLocked(true, callbacks));
        put5(segment5, OPCODE_GET_EFFECT, new OpGetEffect(false, callbacks));
        put5(segment5, OPCODE_GET_EFFECT_EXPLICIT, new OpGetEffect(true, callbacks));
        put5(segment5, OPCODE_ADD_SOUL_GEM, new OpAddSoulGem(false, callbacks));
        put5(segment5, OPCODE_ADD_SOUL_GEM_EXPLICIT, new OpAddSoulGem(true, callbacks));
        put3(segment3, OPCODE_REMOVE_SOUL_GEM, new OpRemoveSoulGem(false, callbacks));
        put3(segment3, OPCODE_REMOVE_SOUL_GEM_EXPLICIT, new OpRemoveSoulGem(true, callbacks));
        put5(segment5, OPCODE_DROP, new OpDrop(false, callbacks));
        put5(segment5, OPCODE_DROP_EXPLICIT, new OpDrop(true, callbacks));
        put5(segment5, OPCODE_DROP_SOUL_GEM, new OpDropSoulGem(false, callbacks));
        put5(segment5, OPCODE_DROP_SOUL_GEM_EXPLICIT, new OpDropSoulGem(true, callbacks));
        put5(segment5, OPCODE_GET_ATTACKED, new OpGetAttacked(false, callbacks));
        put5(segment5, OPCODE_GET_ATTACKED_EXPLICIT, new OpGetAttacked(true, callbacks));
        put5(segment5, OPCODE_GET_WEAPON_DRAWN, new OpGetWeaponDrawn(false, callbacks));
        put5(segment5, OPCODE_GET_WEAPON_DRAWN_EXPLICIT, new OpGetWeaponDrawn(true, callbacks));
        put5(segment5, OPCODE_GET_SPELL_READIED, new OpGetSpellReadied(false, callbacks));
        put5(segment5, OPCODE_GET_SPELL_READIED_EXPLICIT, new OpGetSpellReadied(true, callbacks));
        put5(segment5, OPCODE_GET_SPELL_EFFECTS, new OpGetSpellEffects(false, callbacks));
        put5(segment5, OPCODE_GET_SPELL_EFFECTS_EXPLICIT, new OpGetSpellEffects(true, callbacks));
        put5(segment5, OPCODE_GET_CURRENT_TIME, new OpGetCurrentTime(callbacks));
        put5(segment5, OPCODE_SET_DELETE, new OpSetDelete(false, callbacks));
        put5(segment5, OPCODE_SET_DELETE_EXPLICIT, new OpSetDelete(true, callbacks));
        put5(segment5, OPCODE_GET_SQUARE_ROOT, new OpGetSquareRoot());
        put5(segment5, OPCODE_FALL, new OpFall(false, callbacks));
        put5(segment5, OPCODE_FALL_EXPLICIT, new OpFall(true, callbacks));
        put5(segment5, OPCODE_GET_STANDING_PC, new OpGetStandingPc(false, callbacks));
        put5(segment5, OPCODE_GET_STANDING_PC_EXPLICIT, new OpGetStandingPc(true, callbacks));
        put5(segment5, OPCODE_GET_STANDING_ACTOR, new OpGetStandingActor(false, callbacks));
        put5(segment5, OPCODE_GET_STANDING_ACTOR_EXPLICIT, new OpGetStandingActor(true, callbacks));
        put5(segment5, OPCODE_GET_COLLIDING_PC, new OpGetCollidingPc(false, callbacks));
        put5(segment5, OPCODE_GET_COLLIDING_PC_EXPLICIT, new OpGetCollidingPc(true, callbacks));
        put5(segment5, OPCODE_GET_COLLIDING_ACTOR, new OpGetCollidingActor(false, callbacks));
        put5(segment5, OPCODE_GET_COLLIDING_ACTOR_EXPLICIT, new OpGetCollidingActor(true, callbacks));
        put5(segment5, OPCODE_HURT_STANDING_ACTOR, new OpHurtStandingActor(false, callbacks));
        put5(segment5, OPCODE_HURT_STANDING_ACTOR_EXPLICIT, new OpHurtStandingActor(true, callbacks));
        put5(segment5, OPCODE_HURT_COLLIDING_ACTOR, new OpHurtCollidingActor(false, callbacks));
        put5(segment5, OPCODE_HURT_COLLIDING_ACTOR_EXPLICIT, new OpHurtCollidingActor(true, callbacks));
        put5(segment5, OPCODE_GET_WIND_SPEED, new OpGetWindSpeed(callbacks));
        put5(segment5, OPCODE_HIT_ON_ME, new OpHitOnMe(false, callbacks));
        put5(segment5, OPCODE_HIT_ON_ME_EXPLICIT, new OpHitOnMe(true, callbacks));
        put5(segment5, OPCODE_HIT_ATTEMPT_ON_ME, new OpHitAttemptOnMe(false, callbacks));
        put5(segment5, OPCODE_HIT_ATTEMPT_ON_ME_EXPLICIT, new OpHitAttemptOnMe(true, callbacks));
        put5(segment5, OPCODE_DISABLE_TELEPORTING, new OpEnableTeleporting(false, callbacks));
        put5(segment5, OPCODE_ENABLE_TELEPORTING, new OpEnableTeleporting(true, callbacks));
        put5(segment5, OPCODE_SHOW_VARS, new OpShowVars(false, callbacks));
        put5(segment5, OPCODE_SHOW_VARS_EXPLICIT, new OpShowVars(true, callbacks));
        put5(segment5, OPCODE_SHOW, new OpShow(false, callbacks));
        put5(segment5, OPCODE_SHOW_EXPLICIT, new OpShow(true, callbacks));
        put5(segment5, OPCODE_TOGGLE_GOD_MODE, new OpToggleGodMode(callbacks));
        put5(segment5, OPCODE_TOGGLE_SCRIPTS, new OpToggleScripts(callbacks));
        put5(segment5, OPCODE_DISABLE_LEVITATION, new OpEnableLevitation(false, callbacks));
        put5(segment5, OPCODE_ENABLE_LEVITATION, new OpEnableLevitation(true, callbacks));
        put5(segment5, OPCODE_CAST, new OpCast(false, callbacks));
        put5(segment5, OPCODE_CAST_EXPLICIT, new OpCast(true, callbacks));
        put5(segment5, OPCODE_EXPLODE_SPELL, new OpExplodeSpell(false, callbacks));
        put5(segment5, OPCODE_EXPLODE_SPELL_EXPLICIT, new OpExplodeSpell(true, callbacks));
        put5(segment5, OPCODE_GET_PC_IN_JAIL, new OpGetPcInJail(callbacks));
        put5(segment5, OPCODE_GET_PC_TRAVELING, new OpGetPcTraveling(callbacks));
        put3(segment3, OPCODE_BETA_COMMENT, new OpBetaComment(false, callbacks));
        put3(segment3, OPCODE_BETA_COMMENT_EXPLICIT, new OpBetaComment(true, callbacks));
        put5(segment5, OPCODE_ADD_TO_LEV_CREATURE, new OpAddToLevCreature(callbacks));
        put5(segment5, OPCODE_REMOVE_FROM_LEV_CREATURE, new OpRemoveFromLevCreature(callbacks));
        put5(segment5, OPCODE_ADD_TO_LEV_ITEM, new OpAddToLevItem(callbacks));
        put5(segment5, OPCODE_REMOVE_FROM_LEV_ITEM, new OpRemoveFromLevItem(callbacks));
        put3(segment3, OPCODE_SHOW_SCENE_GRAPH, new OpShowSceneGraph(false, callbacks));
        put3(segment3, OPCODE_SHOW_SCENE_GRAPH_EXPLICIT, new OpShowSceneGraph(true, callbacks));
        put5(segment5, OPCODE_TOGGLE_BORDERS, new OpToggleBorders(callbacks));
        put5(segment5, OPCODE_TOGGLE_NAV_MESH, new OpToggleNavMesh(callbacks));
        put5(segment5, OPCODE_TOGGLE_ACTORS_PATHS, new OpToggleActorsPaths(callbacks));
        put5(segment5, OPCODE_SET_NAV_MESH_NUMBER_TO_RENDER, new OpSetNavMeshNumberToRender(callbacks));
        put5(segment5, OPCODE_REPAIRED_ON_ME, new OpRepairedOnMe(false, callbacks));
        put5(segment5, OPCODE_REPAIRED_ON_ME_EXPLICIT, new OpRepairedOnMe(true, callbacks));
        put5(segment5, OPCODE_TOGGLE_RECAST_MESH, new OpToggleRecastMesh(callbacks));
        put5(segment5, OPCODE_HELP, new OpHelp(callbacks));
        put5(segment5, OPCODE_RELOAD_LUA, new OpReloadLua(callbacks));
        put5(segment5, OPCODE_TEST_MODELS, new OpTestModels(callbacks));
    }

    public static void installOpcodes(Map<Integer, MwOpcode.Opcode0> segment5,
                                      Map<Integer, MwOpcode.Opcode1> segment3) {
        installOpcodes(segment5, segment3, new Callbacks() {
        });
    }

    // OpenMW components/compiler/extensions0.cpp:219-332 @ f4bec41
    public static List<Keyword> keywords() {
        List<Keyword> keywords = new ArrayList<>();
        keywords.add(new Keyword("menumode", true, 'l', "", OPCODE_MENU_MODE, -1));
        keywords.add(new Keyword("random", true, 'f', "l", OPCODE_RANDOM, -1));
        keywords.add(new Keyword("scriptrunning", true, 'l', "c", OPCODE_SCRIPT_RUNNING, -1));
        keywords.add(new Keyword("startscript", false, '\0', "c", OPCODE_START_SCRIPT, OPCODE_START_SCRIPT_EXPLICIT));
        keywords.add(new Keyword("stopscript", false, '\0', "c", OPCODE_STOP_SCRIPT, -1));
        keywords.add(new Keyword("getsecondspassed", true, 'f', "", OPCODE_GET_SECONDS_PASSED, -1));
        keywords.add(new Keyword("enable", false, '\0', "x", OPCODE_ENABLE, OPCODE_ENABLE_EXPLICIT));
        keywords.add(new Keyword("disable", false, '\0', "x", OPCODE_DISABLE, OPCODE_DISABLE_EXPLICIT));
        keywords.add(new Keyword("getdisabled", true, 'l', "x", OPCODE_GET_DISABLED, OPCODE_GET_DISABLED_EXPLICIT));
        keywords.add(new Keyword("xbox", true, 'l', "", OPCODE_XBOX, -1));
        keywords.add(new Keyword("onactivate", true, 'l', "", OPCODE_ON_ACTIVATE, OPCODE_ON_ACTIVATE_EXPLICIT));
        keywords.add(new Keyword("activate", false, '\0', "x", OPCODE_ACTIVATE, OPCODE_ACTIVATE_EXPLICIT));
        keywords.add(new Keyword("lock", false, '\0', "/l", OPCODE_LOCK, OPCODE_LOCK_EXPLICIT));
        keywords.add(new Keyword("unlock", false, '\0', "", OPCODE_UNLOCK, OPCODE_UNLOCK_EXPLICIT));
        keywords.add(new Keyword("cast", false, '\0', "SS", OPCODE_CAST, OPCODE_CAST_EXPLICIT));
        keywords.add(new Keyword("explodespell", false, '\0', "S", OPCODE_EXPLODE_SPELL, OPCODE_EXPLODE_SPELL_EXPLICIT));
        keywords.add(new Keyword("togglecollisionboxes", false, '\0', "", OPCODE_TOGGLE_COLLISION_BOXES, -1));
        keywords.add(new Keyword("togglecollisiongrid", false, '\0', "", OPCODE_TOGGLE_COLLISION_DEBUG, -1));
        keywords.add(new Keyword("tcb", false, '\0', "", OPCODE_TOGGLE_COLLISION_BOXES, -1));
        keywords.add(new Keyword("tcg", false, '\0', "", OPCODE_TOGGLE_COLLISION_DEBUG, -1));
        keywords.add(new Keyword("twf", false, '\0', "", OPCODE_TOGGLE_WIREFRAME, -1));
        keywords.add(new Keyword("togglewireframe", false, '\0', "", OPCODE_TOGGLE_WIREFRAME, -1));
        keywords.add(new Keyword("fadein", false, '\0', "f", OPCODE_FADE_IN, -1));
        keywords.add(new Keyword("fadeout", false, '\0', "f", OPCODE_FADE_OUT, -1));
        keywords.add(new Keyword("fadeto", false, '\0', "ff", OPCODE_FADE_TO, -1));
        keywords.add(new Keyword("togglewater", false, '\0', "", OPCODE_TOGGLE_WATER, -1));
        keywords.add(new Keyword("twa", false, '\0', "", OPCODE_TOGGLE_WATER, -1));
        keywords.add(new Keyword("toggleworld", false, '\0', "", OPCODE_TOGGLE_WORLD, -1));
        keywords.add(new Keyword("tw", false, '\0', "", OPCODE_TOGGLE_WORLD, -1));
        keywords.add(new Keyword("togglepathgrid", false, '\0', "", OPCODE_TOGGLE_PATHGRID, -1));
        keywords.add(new Keyword("tpg", false, '\0', "", OPCODE_TOGGLE_PATHGRID, -1));
        keywords.add(new Keyword("dontsaveobject", false, '\0', "", OPCODE_DONTSAVE_OBJECT, -1));
        keywords.add(new Keyword("pcforce1stperson", false, '\0', "", OPCODE_PC_FORCE_1ST_PERSON, -1));
        keywords.add(new Keyword("pcforce3rdperson", false, '\0', "", OPCODE_PC_FORCE_3RD_PERSON, -1));
        keywords.add(new Keyword("pcget3rdperson", true, 'l', "", OPCODE_PC_GET_3RD_PERSON, -1));
        keywords.add(new Keyword("togglevanitymode", false, '\0', "", OPCODE_TOGGLE_VANITY_MODE, -1));
        keywords.add(new Keyword("tvm", false, '\0', "", OPCODE_TOGGLE_VANITY_MODE, -1));
        keywords.add(new Keyword("getpcsleep", true, 'l', "", OPCODE_GET_PC_SLEEP, -1));
        keywords.add(new Keyword("getpcjumping", true, 'l', "", OPCODE_GET_PC_JUMPING, -1));
        keywords.add(new Keyword("wakeuppc", false, '\0', "", OPCODE_WAKE_UP_PC, -1));
        keywords.add(new Keyword("playbink", false, '\0', "Sl", OPCODE_PLAY_BINK, -1));
        keywords.add(new Keyword("payfine", false, '\0', "", OPCODE_PAY_FINE, -1));
        keywords.add(new Keyword("payfinethief", false, '\0', "", OPCODE_PAY_FINE_THIEF, -1));
        keywords.add(new Keyword("gotojail", false, '\0', "", OPCODE_GO_TO_JAIL, -1));
        keywords.add(new Keyword("getlocked", true, 'l', "", OPCODE_GET_LOCKED, OPCODE_GET_LOCKED_EXPLICIT));
        keywords.add(new Keyword("geteffect", true, 'l', "S", OPCODE_GET_EFFECT, OPCODE_GET_EFFECT_EXPLICIT));
        keywords.add(new Keyword("addsoulgem", false, '\0', "ccX", OPCODE_ADD_SOUL_GEM, OPCODE_ADD_SOUL_GEM_EXPLICIT));
        keywords.add(new Keyword("removesoulgem", false, '\0', "c/l", OPCODE_REMOVE_SOUL_GEM, OPCODE_REMOVE_SOUL_GEM_EXPLICIT));
        keywords.add(new Keyword("drop", false, '\0', "cl", OPCODE_DROP, OPCODE_DROP_EXPLICIT));
        keywords.add(new Keyword("dropsoulgem", false, '\0', "c", OPCODE_DROP_SOUL_GEM, OPCODE_DROP_SOUL_GEM_EXPLICIT));
        keywords.add(new Keyword("getattacked", true, 'l', "", OPCODE_GET_ATTACKED, OPCODE_GET_ATTACKED_EXPLICIT));
        keywords.add(new Keyword("getweapondrawn", true, 'l', "", OPCODE_GET_WEAPON_DRAWN, OPCODE_GET_WEAPON_DRAWN_EXPLICIT));
        keywords.add(new Keyword("getspellreadied", true, 'l', "", OPCODE_GET_SPELL_READIED, OPCODE_GET_SPELL_READIED_EXPLICIT));
        keywords.add(new Keyword("getspelleffects", true, 'l', "c", OPCODE_GET_SPELL_EFFECTS, OPCODE_GET_SPELL_EFFECTS_EXPLICIT));
        keywords.add(new Keyword("getcurrenttime", true, 'f', "", OPCODE_GET_CURRENT_TIME, -1));
        keywords.add(new Keyword("setdelete", false, '\0', "l", OPCODE_SET_DELETE, OPCODE_SET_DELETE_EXPLICIT));
        keywords.add(new Keyword("getsquareroot", true, 'f', "f", OPCODE_GET_SQUARE_ROOT, -1));
        keywords.add(new Keyword("fall", false, '\0', "", OPCODE_FALL, OPCODE_FALL_EXPLICIT));
        keywords.add(new Keyword("getstandingpc", true, 'l', "", OPCODE_GET_STANDING_PC, OPCODE_GET_STANDING_PC_EXPLICIT));
        keywords.add(new Keyword("getstandingactor", true, 'l', "", OPCODE_GET_STANDING_ACTOR, OPCODE_GET_STANDING_ACTOR_EXPLICIT));
        keywords.add(new Keyword("getcollidingpc", true, 'l', "", OPCODE_GET_COLLIDING_PC, OPCODE_GET_COLLIDING_PC_EXPLICIT));
        keywords.add(new Keyword("getcollidingactor", true, 'l', "", OPCODE_GET_COLLIDING_ACTOR, OPCODE_GET_COLLIDING_ACTOR_EXPLICIT));
        keywords.add(new Keyword("hurtstandingactor", false, '\0', "f", OPCODE_HURT_STANDING_ACTOR, OPCODE_HURT_STANDING_ACTOR_EXPLICIT));
        keywords.add(new Keyword("hurtcollidingactor", false, '\0', "f", OPCODE_HURT_COLLIDING_ACTOR, OPCODE_HURT_COLLIDING_ACTOR_EXPLICIT));
        keywords.add(new Keyword("getwindspeed", true, 'f', "", OPCODE_GET_WIND_SPEED, -1));
        keywords.add(new Keyword("hitonme", true, 'l', "S", OPCODE_HIT_ON_ME, OPCODE_HIT_ON_ME_EXPLICIT));
        keywords.add(new Keyword("hitattemptonme", true, 'l', "S", OPCODE_HIT_ATTEMPT_ON_ME, OPCODE_HIT_ATTEMPT_ON_ME_EXPLICIT));
        keywords.add(new Keyword("disableteleporting", false, '\0', "", OPCODE_DISABLE_TELEPORTING, -1));
        keywords.add(new Keyword("enableteleporting", false, '\0', "", OPCODE_ENABLE_TELEPORTING, -1));
        keywords.add(new Keyword("showvars", false, '\0', "", OPCODE_SHOW_VARS, OPCODE_SHOW_VARS_EXPLICIT));
        keywords.add(new Keyword("show", false, '\0', "c", OPCODE_SHOW, OPCODE_SHOW_EXPLICIT));
        keywords.add(new Keyword("sv", false, '\0', "", OPCODE_SHOW_VARS, OPCODE_SHOW_VARS_EXPLICIT));
        keywords.add(new Keyword("tgm", false, '\0', "", OPCODE_TOGGLE_GOD_MODE, -1));
        keywords.add(new Keyword("togglegodmode", false, '\0', "", OPCODE_TOGGLE_GOD_MODE, -1));
        keywords.add(new Keyword("togglescripts", false, '\0', "", OPCODE_TOGGLE_SCRIPTS, -1));
        keywords.add(new Keyword("disablelevitation", false, '\0', "", OPCODE_DISABLE_LEVITATION, -1));
        keywords.add(new Keyword("enablelevitation", false, '\0', "", OPCODE_ENABLE_LEVITATION, -1));
        keywords.add(new Keyword("getpcinjail", true, 'l', "", OPCODE_GET_PC_IN_JAIL, -1));
        keywords.add(new Keyword("getpctraveling", true, 'l', "", OPCODE_GET_PC_TRAVELING, -1));
        keywords.add(new Keyword("betacomment", false, '\0', "/S", OPCODE_BETA_COMMENT, OPCODE_BETA_COMMENT_EXPLICIT));
        keywords.add(new Keyword("bc", false, '\0', "/S", OPCODE_BETA_COMMENT, OPCODE_BETA_COMMENT_EXPLICIT));
        keywords.add(new Keyword("ori", false, '\0', "/S", OPCODE_BETA_COMMENT, OPCODE_BETA_COMMENT_EXPLICIT));
        keywords.add(new Keyword("outputrefinfo", false, '\0', "/S", OPCODE_BETA_COMMENT, OPCODE_BETA_COMMENT_EXPLICIT));
        keywords.add(new Keyword("showscenegraph", false, '\0', "/l", OPCODE_SHOW_SCENE_GRAPH, OPCODE_SHOW_SCENE_GRAPH_EXPLICIT));
        keywords.add(new Keyword("ssg", false, '\0', "/l", OPCODE_SHOW_SCENE_GRAPH, OPCODE_SHOW_SCENE_GRAPH_EXPLICIT));
        keywords.add(new Keyword("addtolevcreature", false, '\0', "ccl", OPCODE_ADD_TO_LEV_CREATURE, -1));
        keywords.add(new Keyword("removefromlevcreature", false, '\0', "ccl", OPCODE_REMOVE_FROM_LEV_CREATURE, -1));
        keywords.add(new Keyword("addtolevitem", false, '\0', "ccl", OPCODE_ADD_TO_LEV_ITEM, -1));
        keywords.add(new Keyword("removefromlevitem", false, '\0', "ccl", OPCODE_REMOVE_FROM_LEV_ITEM, -1));
        keywords.add(new Keyword("tb", false, '\0', "", OPCODE_TOGGLE_BORDERS, -1));
        keywords.add(new Keyword("toggleborders", false, '\0', "", OPCODE_TOGGLE_BORDERS, -1));
        keywords.add(new Keyword("togglenavmesh", false, '\0', "", OPCODE_TOGGLE_NAV_MESH, -1));
        keywords.add(new Keyword("tap", false, '\0', "", OPCODE_TOGGLE_ACTORS_PATHS, -1));
        keywords.add(new Keyword("toggleactorspaths", false, '\0', "", OPCODE_TOGGLE_ACTORS_PATHS, -1));
        keywords.add(new Keyword("setnavmeshnumber", false, '\0', "l", OPCODE_SET_NAV_MESH_NUMBER_TO_RENDER, -1));
        keywords.add(new Keyword("repairedonme", true, 'l', "S", OPCODE_REPAIRED_ON_ME, OPCODE_REPAIRED_ON_ME_EXPLICIT));
        keywords.add(new Keyword("togglerecastmesh", false, '\0', "", OPCODE_TOGGLE_RECAST_MESH, -1));
        keywords.add(new Keyword("help", false, '\0', "", OPCODE_HELP, -1));
        keywords.add(new Keyword("reloadlua", false, '\0', "", OPCODE_RELOAD_LUA, -1));
        keywords.add(new Keyword("testmodels", false, '\0', "", OPCODE_TEST_MODELS, -1));
        keywords.add(new Keyword("t3d", false, '\0', "", OPCODE_TEST_MODELS, -1));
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

    // R()(runtime, false) form (ref.cpp:10-25 @ f4bec41): explicit goes through searchPtr
    // ("" = empty); implicit is the context reference ("" when InterpreterContextImpl has none).
    private static String optionalTarget(MwRuntime runtime, boolean explicit, Callbacks callbacks) {
        if (explicit) {
            String id = runtime.getStringLiteral(runtime.get(0).intValue);
            runtime.pop();
            String found = callbacks.searchPtr(id);
            return found == null ? "" : found;
        }
        if (runtime.getContext() instanceof InterpreterContextImpl impl) {
            return impl.getReference(false) == null ? "" : runtime.getContext().getTarget();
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