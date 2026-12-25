package io.github.jvmmw.render;

import io.github.jvmmw.nif.KfFile;
import io.github.jvmmw.nif.NiKeyframeController;
import io.github.jvmmw.nif.NiKeyframeData;
import io.github.jvmmw.nif.NiSequenceStreamHelper;
import io.github.jvmmw.nif.NiStringExtraData;
import io.github.jvmmw.nif.NiTextKeyExtraData;
import io.github.jvmmw.nif.NifFile;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Headless clip-selection rows for containers: chest lids, sack morphs,
 * and basket flaps all select the same {@code containeropen} /
 * {@code containerclose} groups, and clip-less containers select none
 * (their loot pane still opens in the app; here only the animation
 * state machine is pinned). Synthetic KFs mirror the animated-pack
 * text-key layout and spans; no GL and no game data files are needed.
 * Morph vertex movement itself stays with {@code ContainerMorphTest}
 * (blend math) and GL-manual play.
 */
class ContainerClipSelectionTest {
    private static final String SACK_BONE = "Tri Contain_Com_Sa.00";

    /** Pack-shaped keys: open 0..0.466667, close 0.466667..0.966667. */
    private static List<NiTextKeyExtraData.Key> packKeys() {
        return List.of(
            new NiTextKeyExtraData.Key(0f, "ContainerOpen: start\nSound: AC_sack_open"),
            new NiTextKeyExtraData.Key(0.233125f, "ContainerOpen: loot"),
            new NiTextKeyExtraData.Key(0.466667f, "ContainerOpen: stop\nContainerClose: start"),
            new NiTextKeyExtraData.Key(0.47f, "Sound: AC_sack_close"),
            new NiTextKeyExtraData.Key(0.966667f, "ContainerClose: stop"));
    }

    private static KfFile syntheticKf(String bone, List<NiTextKeyExtraData.Key> keys) {
        NifFile nif = new NifFile();
        NiSequenceStreamHelper seq = new NiSequenceStreamHelper();
        seq.recordName = "NiSequenceStreamHelper";
        seq.extra = 1;
        seq.controller = 3;
        NiTextKeyExtraData text = new NiTextKeyExtraData();
        text.recordName = "NiTextKeyExtraData";
        text.extra = 2;
        text.keys.addAll(keys);
        NiStringExtraData str = new NiStringExtraData();
        str.recordName = "NiStringExtraData";
        str.extra = -1;
        str.data = bone;
        NiKeyframeController ctrl = new NiKeyframeController();
        ctrl.recordName = "NiKeyframeController";
        ctrl.next = -1;
        ctrl.data = 4;
        NiKeyframeData data = new NiKeyframeData();
        data.recordName = "NiKeyframeData";
        nif.records.addAll(List.of(seq, text, str, ctrl, data));
        nif.roots.add(0);
        return KfFile.load(nif, "synthetic.kf");
    }

    private static ContainerOpen.Placed sackPlaced(KfFile kf) {
        SceneNode root = new SceneNode();
        SceneNode bone = new SceneNode();
        bone.name = SACK_BONE;
        root.addChild(bone);
        return new ContainerOpen.Placed(root, "com_sack_01", kf);
    }

    @Test
    void packShapedKfSelectsOpenAndCloseSpans() {
        KfFile kf = syntheticKf(SACK_BONE, packKeys());
        assertTrue(ContainerOpen.hasOpenClip(kf));
        assertTrue(ContainerOpen.hasCloseClip(kf));

        KfFile.IdleLoop open = ContainerOpen.clipLoop(kf, "containeropen");
        assertNotNull(open);
        assertEquals(0f, open.startTime, 1e-4f);
        assertEquals(0.466667f, open.stopTime, 1e-4f);

        KfFile.IdleLoop close = ContainerOpen.clipLoop(kf, "containerclose");
        assertNotNull(close);
        assertEquals(0.466667f, close.startTime, 1e-4f);
        assertEquals(0.966667f, close.stopTime, 1e-4f);

        assertNull(ContainerOpen.clipLoop(kf, "idle"));
    }

    @Test
    void clipLessAndNullKfSelectNoClip() {
        KfFile idleOnly = syntheticKf(SACK_BONE, List.of(
            new NiTextKeyExtraData.Key(0f, "Idle: start"),
            new NiTextKeyExtraData.Key(1f, "Idle: stop")));
        assertFalse(ContainerOpen.hasOpenClip(idleOnly));
        assertFalse(ContainerOpen.hasCloseClip(idleOnly));
        assertNull(ContainerOpen.clipLoop(idleOnly, "containeropen"));
        assertNull(ContainerOpen.clipLoop(idleOnly, "containerclose"));

        assertFalse(ContainerOpen.hasOpenClip(null));
        assertFalse(ContainerOpen.hasCloseClip(null));
        assertNull(ContainerOpen.clipLoop(null, "containeropen"));
    }

    @Test
    void sackPlacedOpensThenClosesThroughActivate() {
        ContainerOpen containers = new ContainerOpen();
        ContainerOpen.Placed placed = sackPlaced(syntheticKf(SACK_BONE, packKeys()));
        containers.containers.add(placed);
        assertTrue(placed.hasOpen());
        assertTrue(placed.hasClose());

        String opened = containers.activate(new ContainerOpen.Hit(placed, 0f));
        assertEquals("cont com_sack_01 containeropen", opened);
        assertTrue(placed.opened);
        assertTrue(placed.moving);
        for (int i = 0; i < 12; i++) {
            containers.process(0.05f);
        }
        assertFalse(placed.moving);
        assertTrue(placed.opened);

        String closed = containers.activate(new ContainerOpen.Hit(placed, 0f));
        assertEquals("cont com_sack_01 containerclose", closed);
        assertFalse(placed.opened);
        assertTrue(placed.closing);
        for (int i = 0; i < 12; i++) {
            containers.process(0.05f);
        }
        assertFalse(placed.moving);
        assertFalse(placed.closing);
        assertFalse(placed.opened);
    }

    @Test
    void clipLessPlacedReportsNoClipAndStaysClosed() {
        ContainerOpen containers = new ContainerOpen();
        KfFile idleOnly = syntheticKf(SACK_BONE, List.of(
            new NiTextKeyExtraData.Key(0f, "Idle: start"),
            new NiTextKeyExtraData.Key(1f, "Idle: stop")));
        ContainerOpen.Placed placed = sackPlaced(idleOnly);
        containers.containers.add(placed);
        assertFalse(placed.hasOpen());

        String msg = containers.activate(new ContainerOpen.Hit(placed, 0f));
        assertEquals("cont com_sack_01 no containeropen", msg);
        assertFalse(placed.opened);
        assertFalse(placed.moving);
    }

    @Test
    void closeAnimatedNeedsACloseClip() {
        ContainerOpen containers = new ContainerOpen();
        // Open-only KF: pane-close must not claim a close animation ran
        // ("no containerclose" contains the group name as a substring).
        KfFile openOnly = syntheticKf(SACK_BONE, List.of(
            new NiTextKeyExtraData.Key(0f, "ContainerOpen: start"),
            new NiTextKeyExtraData.Key(0.466667f, "ContainerOpen: stop")));
        ContainerOpen.Placed placed = sackPlaced(openOnly);
        containers.containers.add(placed);
        assertTrue(placed.hasOpen());
        assertFalse(placed.hasClose());
        placed.opened = true;
        assertFalse(containers.closeAnimated(placed));

        ContainerOpen.Placed full = sackPlaced(syntheticKf(SACK_BONE, packKeys()));
        containers.containers.add(full);
        full.opened = true;
        assertTrue(containers.closeAnimated(full));
        assertTrue(full.closing);

        assertFalse(containers.closeAnimated(null));
    }
}
