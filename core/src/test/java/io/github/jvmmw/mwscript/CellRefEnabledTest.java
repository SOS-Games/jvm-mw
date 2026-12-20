package io.github.jvmmw.mwscript;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.jvmmw.actor.PlayerIdentity;
import io.github.jvmmw.esm.CellRef;
import io.github.jvmmw.esm.EsmFile;

/**
 * Slice 3 (B, enabled only) of batch-next9: CellRef.enabled wiring.
 *
 * <p>Upstream anchors @ f4bec41: OpenMW apps/openmw/mwworld/refdata.hpp:59
 * (mEnabled bitfield); OpenMW apps/openmw/mwworld/refdata.cpp:75-85 (fresh
 * cell load defaults enabled true), :222-243 (isEnabled/enable/disable);
 * OpenMW apps/openmw/mwscript/miscextensions.cpp:240-290 (OpEnable /
 * OpDisable with explicit searchPtr miss report / OpGetDisabled push);
 * OpenMW apps/openmw/mwscript/dialogueextensions.cpp:160-190
 * (OpForceGreeting silent return when disabled at :168-169);
 * OpenMW apps/openmw/mwworld/worldimp.cpp:600-639 (searchPtr finds disabled
 * refs), :718-738 (enable), :758-785 (disable; player throw at :767-768
 * unreachable here, no player CellRef).
 *
 * <p>Parent-owned wiring (this file mirrors it, never claims it exists):
 * CellRef.java gains {@code public boolean enabled = true;}; the JvmMwApp
 * misc-anon callbacks (JvmMwApp.java:5594-5619) gain
 * enableObject/disableObject/isEnabled/searchPtr resolving via
 * {@code world.resolveExplicit(id, false)} (searchPtr returns the id when
 * found, else ""); the JvmMwApp dialogue-anon isEnabled
 * (JvmMwApp.java:5511-5515) repoints to {@code ref.enabled}. AppWorld.java:
 * 98-115 (resolveExplicit) is explicitly unchanged: it must NOT skip
 * disabled refs. This test therefore does not compile until the parent adds
 * the CellRef.enabled field.
 *
 * <p>Limitation: the production JvmMwApp anons are app-class code and are
 * not headless-testable (same accepted limitation as MwMiscExtensionsTest).
 * The MirrorMisc/MirrorDialogue bridges below are test-local mirrors of
 * that parent shape over real CellRef objects (patterns:
 * MwMiscExtensionsTest.FakeMisc :17-34, DeferredDialogueOpcodesTest
 * MirrorBridge :66-157), driven through the real opcode classes and a real
 * AppWorld.
 */
class CellRefEnabledTest {

    private static String lower(String id) {
        return id == null ? null : id.toLowerCase(Locale.ROOT);
    }

    private static CellRef ref(String refId) {
        CellRef ref = new CellRef();
        ref.refId = refId;
        return ref;
    }

    /**
     * Test-local mirror of the parent JvmMwApp misc-anon overrides:
     * String ids resolve case-insensitively to real CellRefs (the
     * resolveExplicit(id, false) shape); searchPtr returns the queried id
     * when found, else "" (OpenMW miscextensions.cpp:263 @ f4bec41).
     */
    private static final class MirrorMisc implements MiscExtensions.Callbacks {
        final Map<String, CellRef> refs = new HashMap<>();
        final List<String> errors = new ArrayList<>();

        CellRef resolve(String id) {
            return id == null ? null : refs.get(lower(id));
        }

        // OpenMW miscextensions.cpp:240-249 @ f4bec41 (OpEnable -> World::enable).
        @Override public void enableObject(String id) {
            CellRef ref = resolve(id);
            if (ref != null) {
                ref.enabled = true;
            }
        }

        // OpenMW miscextensions.cpp:251-279 @ f4bec41 (OpDisable -> World::disable).
        @Override public void disableObject(String id) {
            CellRef ref = resolve(id);
            if (ref != null) {
                ref.enabled = false;
            }
        }

        // OpenMW miscextensions.cpp:281-290 @ f4bec41 (OpGetDisabled -> !isEnabled).
        @Override public boolean isEnabled(String id) {
            CellRef ref = resolve(id);
            return ref != null && ref.enabled;
        }

        // OpenMW miscextensions.cpp:263 @ f4bec41 (explicit OpDisable searchPtr).
        @Override public String searchPtr(String id) {
            return resolve(id) != null ? id : "";
        }

        @Override public void logError(String message) {
            errors.add(message);
        }
    }

    /**
     * Test-local mirror of the parent JvmMwApp dialogue-anon isEnabled
     * repoint, over the same real CellRef map as MirrorMisc. isActor /
     * getScript are stubbed as in DeferredDialogueOpcodesTest.java:515-537
     * (scriptless actor): playerIsWerewolf keeps the inert default false.
     */
    private static final class MirrorDialogue implements DialogueExtensions.Callbacks {
        final Map<String, CellRef> refs;
        final List<String> started = new ArrayList<>();

        MirrorDialogue(Map<String, CellRef> refs) {
            this.refs = refs;
        }

        // OpenMW dialogueextensions.cpp:168-169 @ f4bec41 (disabled guard).
        @Override public boolean isEnabled(String id) {
            CellRef ref = id == null ? null : refs.get(lower(id));
            return ref != null && ref.enabled;
        }

        @Override public boolean isActor(String id) {
            return id != null && refs.get(lower(id)) != null;
        }

        @Override public String getScript(String id) {
            return "";
        }

        @Override public void startDialogue(String id) {
            started.add(id);
        }
    }

    private static ExtensionOpcodeTestSupport.FakeContext contextFor(String target) {
        ExtensionOpcodeTestSupport.FakeContext context = new ExtensionOpcodeTestSupport.FakeContext();
        context.target = target;
        return context;
    }

    @Test
    void freshRefDefaultsEnabled() {
        // OpenMW refdata.cpp:75-85 @ f4bec41: CellRef-ctor mEnabled(true).
        assertTrue(new CellRef().enabled);
        assertTrue(ref("aldred").enabled);
    }

    @Test
    void disableImplicitThenGetDisabledThenEnableRoundTrip() {
        // OpenMW miscextensions.cpp:240-290 @ f4bec41 (implicit forms ride
        // the context target; GetDisabled pushes !isEnabled, :288).
        CellRef aldred = ref("aldred");
        MirrorMisc misc = new MirrorMisc();
        misc.refs.put("aldred", aldred);
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("aldred");

        new MiscExtensions.OpDisable(false, misc)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertFalse(aldred.enabled);

        MwRuntime disabled = ExtensionOpcodeTestSupport.runtime(context);
        new MiscExtensions.OpGetDisabled(false, misc).execute(disabled);
        assertEquals(1, disabled.get(0).intValue);

        new MiscExtensions.OpEnable(false, misc)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertTrue(aldred.enabled);

        MwRuntime enabled = ExtensionOpcodeTestSupport.runtime(context);
        new MiscExtensions.OpGetDisabled(false, misc).execute(enabled);
        assertEquals(0, enabled.get(0).intValue);
    }

    @Test
    void disableExplicitFoundDisablesResolvedRefViaSearchPtr() {
        // OpenMW miscextensions.cpp:258-278 @ f4bec41: explicit form resolves
        // through searchPtr first, then disables the found ptr.
        CellRef aldred = ref("aldred");
        MirrorMisc misc = new MirrorMisc();
        misc.refs.put("aldred", aldred);

        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(contextFor("aldred"), "aldred");
        runtime.push(0);
        new MiscExtensions.OpDisable(true, misc).execute(runtime);

        assertFalse(aldred.enabled);
        assertTrue(misc.errors.isEmpty());
    }

    @Test
    void disableExplicitMissingReportsAndLeavesMapUntouched() {
        // OpenMW miscextensions.cpp:263-271 @ f4bec41: explicit searchPtr
        // empty -> report + log, no disable call. Extends the pin at
        // MwMiscExtensionsTest.java:133-144 from a recording fake to real refs.
        CellRef aldred = ref("aldred");
        MirrorMisc misc = new MirrorMisc();
        misc.refs.put("aldred", aldred);
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("aldred");

        MwRuntime runtime = ExtensionOpcodeTestSupport.runtime(context, "missing");
        runtime.push(0);
        new MiscExtensions.OpDisable(true, misc).execute(runtime);

        assertEquals(1, context.reports.size());
        assertTrue(context.reports.get(0).startsWith("Failed to find an instance of object "));
        assertEquals(List.of(context.reports.get(0)), misc.errors);
        assertEquals(1, misc.refs.size());
        assertTrue(aldred.enabled);
    }

    @Test
    void forceGreetingSilentWhenDisabledThenStartsAfterMiscEnable() {
        // OpenMW dialogueextensions.cpp:160-190 @ f4bec41: disabled returns
        // silently at :168-169 (no startDialogue, no report); enabling the
        // same real CellRef through the Misc mirror lets it start.
        CellRef aldred = ref("aldred");
        MirrorMisc misc = new MirrorMisc();
        misc.refs.put("aldred", aldred);
        MirrorDialogue dialogue = new MirrorDialogue(misc.refs);
        ExtensionOpcodeTestSupport.FakeContext context = contextFor("aldred");

        new MiscExtensions.OpDisable(false, misc)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertFalse(aldred.enabled);

        new DialogueExtensions.OpForceGreeting(false, dialogue)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertTrue(dialogue.started.isEmpty());
        assertTrue(context.reports.isEmpty());

        new MiscExtensions.OpEnable(false, misc)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertTrue(aldred.enabled);

        new DialogueExtensions.OpForceGreeting(false, dialogue)
            .execute(ExtensionOpcodeTestSupport.runtime(context));
        assertEquals(List.of("aldred"), dialogue.started);
        assertTrue(context.reports.isEmpty());
    }

    @Test
    void resolveExplicitStillReturnsDisabledRef() {
        // OpenMW worldimp.cpp:600-639,718-738 @ f4bec41: searchPtr/enable
        // must find disabled refs, so AppWorld.resolveExplicit (deleted-skip
        // only, AppWorld.java:98-115) must not skip disabled. Mirror of the
        // construction in AppWorldTest.java:62-92.
        EsmFile esm = new EsmFile();
        EsmFile.LoadedCell cell = new EsmFile.LoadedCell();
        cell.objects = esm.objects;
        cell.npcs = esm.npcs;
        cell.creatures = esm.creatures;
        cell.races = esm.races;
        cell.classes = esm.classes;
        CellRef deleted = ref("aldred");
        deleted.deleted = true;
        CellRef disabled = ref("aldred");
        disabled.enabled = false;
        cell.refs.add(deleted);
        cell.refs.add(disabled);
        AppWorld world = new AppWorld(() -> cell, new PlayerIdentity(), null);

        assertSame(disabled, world.resolveExplicit("aldred", false));
        assertSame(disabled, world.resolveExplicit("ALDRED", false));
    }
}
