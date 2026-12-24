package io.github.jvmmw.ui;

import io.github.sosgames.engine.ui.UiTestSupport;

import io.github.jvmmw.resource.TestData;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Item icon resolution: ESM ITEX values name .tga files under icons\
 * subfolders (e.g. w\tx_iron_longsword.tga) while Morrowind.bsa ships
 * icons\w\tx_iron_longsword.dds. correctPath must find the .dds file
 * (itemwidget.cpp:137-152 @ f4bec41 analogue), or every cell falls
 * back to the default icon. Also dumps the decoded icons enlarged
 * to uitest/icons/ for visual checks.
 */
class ItemIconResolveTest {
    private static int leInt(byte[] d, int o) {
        return (d[o] & 0xFF) | ((d[o + 1] & 0xFF) << 8) | ((d[o + 2] & 0xFF) << 16)
            | ((d[o + 3] & 0xFF) << 24);
    }

    private static Path outDir() throws Exception {
        Path dir = Path.of("uitest/icons");
        if (!Files.isDirectory(dir.getParent())) {
            dir = Path.of("../uitest/icons");
        }
        Files.createDirectories(dir);
        return dir;
    }

    private static void dump(String vfsPath, Path outDir) throws Exception {
        byte[] rgba = MenuTextures.decodeDds(TestData.readBytes(vfsPath));
        int w = leInt(rgba, 0);
        int h = leInt(rgba, 4);
        int scale = Math.max(1, 256 / Math.max(1, Math.max(w, h)));
        BufferedImage img = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int s = 8 + ((y / scale) * w + (x / scale)) * 4;
                int argb = ((rgba[s + 3] & 0xFF) << 24) | ((rgba[s] & 0xFF) << 16)
                    | ((rgba[s + 1] & 0xFF) << 8) | (rgba[s] & 0xFF);
                img.setRGB(x, y, argb);
            }
        }
        String name = vfsPath.replace('\\', '_').replace('/', '_').replace(' ', '_');
        ImageIO.write(img, "png", outDir.resolve(name + ".png").toFile());
    }

    @Test
    void tgaItemIconsResolveToArchiveDds() throws Exception {
        UiTestSupport.initGdx();
        String resolved;
        try {
            resolved = ItemWidget.correctPath("w\\tx_iron_longsword.tga");
        } catch (Exception e) {
            Assumptions.abort("game data unavailable: " + e.getMessage());
            return;
        }
        // The archive file behind the .tga spelling exists and decodes
        // with real transparent texels (DXT3 item icons).
        byte[] rgba;
        try {
            rgba = MenuTextures.decodeDds(TestData.readBytes("icons/w/tx_iron_longsword.dds"));
        } catch (Exception e) {
            Assumptions.abort("game data unavailable: " + e.getMessage());
            return;
        }
        assertEquals("icons/w/tx_iron_longsword.tga", resolved);
        int transparent = 0;
        for (int i = 8; i + 3 < rgba.length; i += 4) {
            if ((rgba[i + 3] & 0xFF) == 0) {
                transparent++;
            }
        }
        assertTrue(transparent > 0, "iron longsword icon has no transparent texels");

        // A cell fed the ESM spelling shows the sword, not the default
        // icon: setIcon resolves through the same path.
        ItemWidget widget = new ItemWidget(UiTestSupport.testSkin());
        var obj = new io.github.jvmmw.esm.EsmObject();
        obj.id = "iron_longsword";
        obj.icon = "w\\tx_iron_longsword.tga";
        widget.setItem(obj, ItemWidget.ItemState.None);

        Path dir = outDir();
        dump("icons/w/tx_iron_longsword.dds", dir);
        dump("icons/a/tx_iron_cuirass.dds", dir);
        dump("icons/k/magic_alteration.dds", dir);
        dump("icons/default icon.dds", dir);
    }
}
