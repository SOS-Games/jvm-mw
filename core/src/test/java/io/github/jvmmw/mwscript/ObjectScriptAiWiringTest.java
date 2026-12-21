package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.esm.AiPackage;
import io.github.jvmmw.esm.EsmFile;
import io.github.jvmmw.esm.EsmObject;
import io.github.jvmmw.esm.EsmScript;
import io.github.jvmmw.esm.ItemUnit;

/**
 * Object-script event wiring (batch next29 slice 2): AI stack/query/combat
 * opcodes through the real compiler+VM with recording callbacks, plus
 * container-held item locals. Upstream anchors:
 * apps/openmw/mwscript/aiextensions.cpp, mwmechanics/aipackagetypeid.hpp,
 * mwscript/localscripts.cpp @ f4bec41.
 */
class ObjectScriptAiWiringTest {

    private static void addScript(EsmFile esm, String id, String text) {
        EsmScript script = new EsmScript();
        script.id = id;
        script.text = text;
        esm.scripts.put(script.lowerId(), script);
    }

    private static MwScriptHost host(EsmFile esm, Extensions.Callbacks callbacks,
                                     MwScriptHostTest.FakeWorld world) {
        return MwScriptHost.create(esm, new MwGlobalsStore(Map.of(), Map.of()), callbacks,
            world, (ptr, actor) -> null, new MwScriptHostTest.FakeMessages(), null);
    }

    /** Recording AI callbacks with switchable guard answers. */
    static final class RecordingAi implements AiExtensions.Callbacks {
        final List<String> follows = new ArrayList<>();
        final List<String> combats = new ArrayList<>();
        final List<String> wanders = new ArrayList<>();
        boolean found = true;
        boolean deleted;
        boolean dead;
        boolean done = true;
        int lastType = -1;

        @Override public boolean isActor(String id) {
            return "followref".equals(id) || "combatref".equals(id) || "huleeyaref".equals(id);
        }

        @Override public boolean isPlayer(String id) {
            return "player".equals(id);
        }

        @Override public void stackAiFollow(String id, String actorId, String cellId, float duration,
                                            float x, float y, float z, boolean repeat) {
            follows.add(id + "|" + actorId + "|" + cellId + "|" + duration
                + "|" + x + "|" + y + "|" + z + "|" + repeat);
        }

        @Override public void stackAiWander(String id, int range, int duration, int time,
                                            List<Integer> idleList, boolean repeat) {
            wanders.add(id + "|" + range + "|" + duration + "|" + time + "|" + idleList + "|" + repeat);
            done = false;
            lastType = AiPackage.typeIdOf(AiPackage.Kind.WANDER);
        }

        @Override public boolean isAiPackageDone(String id) {
            return done;
        }

        @Override public int getLastRunTypeId(String id) {
            return lastType;
        }

        @Override public boolean isDead(String id) {
            return dead;
        }

        @Override public String searchActor(String id) {
            return found ? id : "";
        }

        @Override public boolean isDeleted(String id) {
            return deleted;
        }

        @Override public void startCombat(String actorId, String targetId) {
            combats.add(actorId + "->" + targetId);
        }
    }

    /**
     * 2a: AiFollow stacks only for a non-player actor, with literal pop
     * order actor/duration/x/y/z (aiextensions.cpp:324-360 @ f4bec41).
     * Player-implicit and unknown-explicit targets stack nothing.
     */
    @Test
    void aiFollowStacksOnlyForNonPlayerActor() {
        EsmFile esm = new EsmFile();
        addScript(esm, "followerscript",
            "Begin followerscript\nAiFollow \"targetnpc\", 24, 1, 2, 3\nEnd\n");
        addScript(esm, "ghostfollow",
            "Begin ghostfollow\nghostnpc->AiFollow \"targetnpc\", 24, 1, 2, 3\nEnd\n");
        EsmObject ghost = new EsmObject();
        ghost.id = "ghostnpc";
        esm.objects.put("ghostnpc", ghost);
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object followRef = new Object();
        world.register(followRef, "followref", "followerscript");
        Object playerRef = new Object();
        world.register(playerRef, "player", "followerscript");
        Object ghostRef = new Object();
        world.register(ghostRef, "ghostref", "ghostfollow");
        RecordingAi ai = new RecordingAi();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.ai = ai;
        MwScriptHost host = host(esm, callbacks, world);

        assertTrue(host.manager().run("followerscript",
            host.contextFor(host.localsForRef(followRef), followRef)));
        assertEquals(List.of("followref|targetnpc||24.0|1.0|2.0|3.0|false"), ai.follows);

        assertTrue(host.manager().run("followerscript",
            host.contextFor(host.localsForRef(playerRef), playerRef)));
        assertTrue(host.manager().run("ghostfollow",
            host.contextFor(host.localsForRef(ghostRef), ghostRef)));
        assertEquals(1, ai.follows.size());
    }

    /**
     * 2b: StartCombat engages only when the target is found, not deleted
     * and not dead (aiextensions.cpp:498-513 @ f4bec41). The Java opcode
     * asks searchActor/isDeleted/isDead; defaults false would pass the
     * last two guards, so the shipped wiring answers them truthfully.
     */
    @Test
    void startCombatGuardsFoundAliveTarget() {
        EsmFile esm = new EsmFile();
        addScript(esm, "combatantscript",
            "Begin combatantscript\nStartCombat \"targetnpc\"\nEnd\n");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object ref = new Object();
        world.register(ref, "combatref", "combatantscript");
        RecordingAi ai = new RecordingAi();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.ai = ai;
        MwScriptHost host = host(esm, callbacks, world);

        ai.found = true;
        ai.deleted = false;
        ai.dead = false;
        assertTrue(host.manager().run("combatantscript",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(List.of("combatref->targetnpc"), ai.combats);

        ai.combats.clear();
        ai.found = false;
        assertTrue(host.manager().run("combatantscript",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(List.of(), ai.combats);

        ai.found = true;
        ai.deleted = true;
        assertTrue(host.manager().run("combatantscript",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(List.of(), ai.combats);

        ai.deleted = false;
        ai.dead = true;
        assertTrue(host.manager().run("combatantscript",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(List.of(), ai.combats);
    }

    /**
     * 2c: GetAIPackageDone/GetCurrentAiPackage read back the stacked
     * package (aiextensions.cpp:181-194,403-422 @ f4bec41) — the
     * HuleeyaFollow shape: restack only when done. Hand values: run 1
     * sees done=1, stacks one wander, then reads type 0 (Wander) and
     * done=0; run 2 stacks nothing and reads the same 0/0.
     */
    @Test
    void aiPackageQueriesReflectLastStackedPackage() {
        EsmFile esm = new EsmFile();
        addScript(esm, "huleeyaprobe",
            "Begin huleeyaprobe\nlong t\nlong d\n"
                + "if ( GetAIPackageDone == 1 )\nAiWander 1000, 0, 0\nendif\n"
                + "set t to GetCurrentAiPackage\nset d to GetAIPackageDone\nEnd\n");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object ref = new Object();
        world.register(ref, "huleeyaref", "huleeyaprobe");
        RecordingAi ai = new RecordingAi();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.ai = ai;
        MwScriptHost host = host(esm, callbacks, world);

        assertTrue(host.manager().run("huleeyaprobe",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(1, ai.wanders.size());
        assertEquals(0, host.localsForRef(ref).mLongs[0]);
        assertEquals(0, host.localsForRef(ref).mLongs[1]);

        assertTrue(host.manager().run("huleeyaprobe",
            host.contextFor(host.localsForRef(ref), ref)));
        assertEquals(1, ai.wanders.size());
        assertEquals(0, host.localsForRef(ref).mLongs[0]);
        assertEquals(0, host.localsForRef(ref).mLongs[1]);
    }

    /** Upstream type ids (aipackagetypeid.hpp:7-25): Escort 2 swaps with Follow 3. */
    @Test
    void aiPackageTypeIdsMatchUpstreamEnum() {
        assertEquals(-1, AiPackage.typeIdOf(null));
        assertEquals(0, AiPackage.typeIdOf(AiPackage.Kind.WANDER));
        assertEquals(1, AiPackage.typeIdOf(AiPackage.Kind.TRAVEL));
        assertEquals(2, AiPackage.typeIdOf(AiPackage.Kind.ESCORT));
        assertEquals(3, AiPackage.typeIdOf(AiPackage.Kind.FOLLOW));
        assertEquals(4, AiPackage.typeIdOf(AiPackage.Kind.ACTIVATE));
    }

    /**
     * 2d: each container-held item unit gets its own locals instance
     * (localscripts.cpp:39-67 @ f4bec41), independent of a sibling unit
     * sharing the record and of the holder ref's instance. Forget evicts
     * only that unit (locals.cpp:32-60 @ f4bec41).
     */
    @Test
    void containerItemGetsOwnLocalsInstance() {
        EsmFile esm = new EsmFile();
        addScript(esm, "itemscript",
            "Begin itemscript\nshort x\nset x to x + 1\nEnd\n");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object holder = new Object();
        world.register(holder, "holderref", "itemscript");
        MwScriptHost host = host(esm, new Extensions.Callbacks(), world);
        ItemUnit unit1 = new ItemUnit("itemrec", null, 1);
        ItemUnit unit2 = new ItemUnit("itemrec", null, 1);

        Locals first = host.localsForItemUnit(unit1, "itemscript");
        assertTrue(host.manager().run("itemscript", host.contextFor(first, unit1)));
        assertTrue(host.manager().run("itemscript", host.contextFor(first, unit1)));
        assertEquals(2, first.mShorts[0]);

        Locals second = host.localsForItemUnit(unit2, "itemscript");
        assertNotSame(first, second);
        assertEquals(0, second.mShorts[0]);
        assertTrue(host.manager().run("itemscript", host.contextFor(second, unit2)));
        assertEquals(1, second.mShorts[0]);
        assertEquals(2, first.mShorts[0]);

        Locals holderLocals = host.localsForRef(holder);
        assertNotSame(first, holderLocals);
        assertNotSame(second, holderLocals);

        host.forgetRef(unit1);
        assertNotSame(first, host.localsForItemUnit(unit1, "itemscript"));
        assertSame(second, host.localsForItemUnit(unit2, "itemscript"));
    }

    /**
     * 2e ported pin 3846 (apps/openmw_tests/mwscript/testscripts.cpp:836-895
     * @ f4bec41): explicit PositionCell stack order target/x/y/z/zRot/cell
     * through the real opcode with recording transformation callbacks.
     * Expected values verbatim from upstream: player, -97274, -94273,
     * 8064, -12, "-12"; AddTopic topics in order.
     */
    @Test
    void openmw3846PositionCellExplicitStackOrder() {
        EsmFile esm = new EsmFile();
        addScript(esm, "issue3846",
            "Begin issue3846\n\nAddtopic -spells...\nAddtopic -magicka...\n\n"
                + "player->PositionCell, -97274, -94273, 8064, -12,-12\n\nEnd");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object ref = new Object();
        world.register(ref, "topicref", "issue3846");
        List<String> topics = new ArrayList<>();
        List<String> moves = new ArrayList<>();
        Extensions.Callbacks callbacks = new Extensions.Callbacks();
        callbacks.dialogue = new DialogueExtensions.Callbacks() {
            @Override public boolean topicExists(String topic) {
                return true;
            }
            @Override public void addTopic(String topic) {
                topics.add(topic);
            }
        };
        callbacks.transformation = new TransformationExtensions.Callbacks() {
            @Override public boolean isPlayer(String id) {
                return "player".equals(id);
            }
            @Override public String findCell(String cellId) {
                return "cell:" + cellId;
            }
            @Override public boolean isExteriorCellHandle(String store) {
                return false;
            }
            @Override public String moveObjectToCell(String ptr, String store,
                                                     float x, float y, float z) {
                moves.add(ptr + "|" + store + "|" + x + "|" + y + "|" + z);
                return ptr;
            }
            @Override public float[] rotationOf(String id) {
                return new float[3];
            }
        };
        // "player" is an NPC record id (isId via NPC search,
        // compilercontext.cpp:90 @ f4bec41); the fixture needs it present.
        io.github.jvmmw.esm.EsmNpc playerNpc = new io.github.jvmmw.esm.EsmNpc();
        playerNpc.id = "player";
        esm.npcs.put("player", playerNpc);
        List<String> errors = new ArrayList<>();
        MwScriptHost host = MwScriptHost.create(esm, new MwGlobalsStore(Map.of(), Map.of()),
            callbacks, world, (ptr, actor) -> null, new MwScriptHostTest.FakeMessages(), errors::add);
        assertTrue(host.manager().run("issue3846",
            host.contextFor(host.localsForRef(ref), ref)), errors.toString());
        assertEquals(List.of("-spells...", "-magicka..."), topics);
        assertEquals(List.of("player|cell:-12|-97274.0|-94273.0|8064.0"), moves);
    }

    /**
     * 2e ported pin 4597 (testscripts.cpp:373-403,907-928 @ f4bec41, runs):
     * c counts (<> then << then <) true, d counts (>< then >> then >)
     * true. For all a,b in [0,100): c == (a<b ? 3 : 0), d == (a>b ? 3 : 0).
     */
    @Test
    void openmw4597ComparisonOperators() {
        EsmFile esm = new EsmFile();
        addScript(esm, "issue4597",
            "Begin issue4597\n\nshort a\nshort b\nshort c\nshort d\n"
                + "\nset c to 0\nset d to 0\n"
                + "\nif ( a <> b )\n    set c to ( c + 1 )\nendif\n"
                + "if ( a << b )\n    set c to ( c + 1 )\nendif\n"
                + "if ( a < b )\n    set c to ( c + 1 )\nendif\n"
                + "\nif ( a >< b )\n    set d to ( d + 1 )\nendif\n"
                + "if ( a >> b )\n    set d to ( d + 1 )\nendif\n"
                + "if ( a > b )\n    set d to ( d + 1 )\nendif\n"
                + "\nEnd");
        MwScriptHostTest.FakeWorld world = new MwScriptHostTest.FakeWorld();
        Object ref = new Object();
        world.register(ref, "cmpref", "issue4597");
        MwScriptHost host = host(esm, new Extensions.Callbacks(), world);
        Locals locals = host.localsForRef(ref);
        for (int a = 0; a < 100; a++) {
            for (int b = 0; b < 100; b++) {
                locals.mShorts[0] = (short) a;
                locals.mShorts[1] = (short) b;
                assertTrue(host.manager().run("issue4597",
                    host.contextFor(locals, ref)));
                assertEquals(a < b ? 3 : 0, locals.mShorts[2], "c a=" + a + " b=" + b);
                assertEquals(a > b ? 3 : 0, locals.mShorts[3], "d a=" + a + " b=" + b);
            }
        }
    }
}
