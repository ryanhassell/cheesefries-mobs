package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ExtraCoats;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.IntBuffer;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ExtraCoatTextureTests {
    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void rendererTracksTheSameFormThroughAgeChanges() {
        var context = new CoatTestContext();
        var squirrels = new SquirrelRenderer(context);
        var otters = new SeaOtterRenderer(context);
        var capybaras = new CapybaraRenderer(context);
        var kit = squirrels.createRenderState();
        var pup = otters.createRenderState();
        var capy = capybaras.createRenderState();
        for (String form : ExtraCoats.catalog().get("squirrel")) {
            kit.coat = pup.coat = capy.coat = form;
            for (boolean baby : new boolean[]{false, true, false}) {
                kit.isBaby = pup.isBaby = capy.isBaby = baby;
                assertEquals(texture(baby ? "squirrel_baby" : "squirrel", form), squirrels.getTextureLocation(kit));
                assertEquals(texture(baby ? "sea_otter_pup" : "sea_otter", form), otters.getTextureLocation(pup));
                assertEquals(texture("capybara", form), capybaras.getTextureLocation(capy));
            }
        }
    }

    @Test void everyCoatHasMatchingUvsDistinctFurAndUnchangedEyesAndProps() throws IOException {
        for (String stem : List.of("squirrel", "squirrel_baby", "sea_otter", "sea_otter_pup", "capybara")) {
            boolean otter = stem.startsWith("sea_otter");
            String species = otter ? "sea_otter" : stem.startsWith("squirrel") ? "squirrel" : "capybara";
            int eye = switch (species) {
                case "squirrel" -> 0xff171416;
                case "sea_otter" -> 0xff130f12;
                default -> 0xff141012;
            };
            var base = load(texture(stem, "base"));
            int w = base.getWidth(), h = base.getHeight();
            var unique = new HashSet<IntBuffer>();
            for (String form : ExtraCoats.catalog().get(species)) {
                var id = texture(stem, form);
                var skin = load(id);
                assertEquals(w, skin.getWidth());
                assertEquals(h, skin.getHeight());
                assertTrue(unique.add(IntBuffer.wrap(skin.getRGB(0, 0, w, h, null, 0, w))), id.toString());
                int props = 0, eyes = 0, changed = 0;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int before = base.getRGB(x, y), after = skin.getRGB(x, y);
                    assertEquals(before >>> 24, after >>> 24);
                    if ((before >>> 24) == 0) continue;
                    if (otter && (y >= 31 || (y >= 27 && x >= 116))) {
                        assertEquals(before, after);
                        props++;
                    } else if (before == eye) {
                        assertEquals(eye, after);
                        eyes++;
                    } else if (before != after) changed++;
                }
                assertEquals(otter ? 500 : 0, props);
                assertTrue(eyes >= 2);
                if (!form.equals("base")) assertTrue(changed > 1000, id.toString());
            }
        }
    }

    private static Identifier texture(String stem, String form) {
        String suffix = form.equals("base") ? "" : "_" + form;
        return Identifier.fromNamespaceAndPath("realistic_worldgen", "textures/entity/" + stem + suffix + ".png");
    }

    private static BufferedImage load(Identifier id) throws IOException {
        var url = ExtraCoatTextureTests.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
        assertNotNull(url, id.toString());
        return ImageIO.read(url);
    }
}
