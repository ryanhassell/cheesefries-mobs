package org.realisticworldgen.client;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;

class WoodlandSkinTests {
    private static BufferedImage skin(String path) throws IOException {
        var url = WoodlandSkinTests.class.getResource("/assets/realistic_worldgen/textures/entity/" + path + ".png");
        assertNotNull(url, path);
        return ImageIO.read(url);
    }

    @Test void boarSkinsCoverEveryFaceOfTheLiveRig() throws IOException {
        for (String name : new String[]{"male", "sow", "piglet"}) {
            boolean young = name.equals("piglet");
            var rows = young ? WildBoarModel.PIGLET : WildBoarModel.ADULT;
            int w = young ? WildBoarModel.PIGLET_W : WildBoarModel.ADULT_W;
            int h = young ? WildBoarModel.PIGLET_H : WildBoarModel.ADULT_H;
            var image = skin("wild_boar/" + name);
            var nets = WildBoarModel.pack(rows, w, h);
            boolean[][] covered = new boolean[h][w];
            for (var box : rows) {
                var origin = nets.get(box.name());
                int span = 2 * (box.w() + box.d());
                for (int y = 0; y < box.d() + box.h(); y++) {
                    int margin = y < box.d() ? box.d() : 0;
                    for (int x = margin; x < span - margin; x++) {
                        covered[origin[1] + y][origin[0] + x] = true;
                    }
                }
            }
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    assertEquals(covered[y][x] ? 255 : 0, image.getRGB(x, y) >>> 24, name + " at " + x + "," + y);
                }
            }
        }
    }

    @Test void owlPupilsSitUnderTheTwoBlinkingLids() throws IOException {
        for (String name : new String[]{"adult", "chick"}) {
            var image = skin("burrowing_owl/" + name);
            // Head front starts at (4,18). The lids cover the outer two columns on either side.
            int pupil = image.getRGB(5, 19);
            assertNotEquals(0, pupil >>> 24);
            assertEquals(pupil, image.getRGB(8, 19));
            for (int y = 19; y <= 20; y++) {
                assertNotEquals(pupil, image.getRGB(6, y));
                assertNotEquals(pupil, image.getRGB(7, y));
                for (int x : new int[]{4, 5, 8, 9}) {
                    assertEquals(255, image.getRGB(48 + x, y - 9) >>> 24);
                }
            }
        }
    }
}
