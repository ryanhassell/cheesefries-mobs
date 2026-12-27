package org.realisticworldgen.client;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.ExtraCoats;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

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
        // Each renderer chooses a native age sheet. The separate paint lookup selects the form.
        for (String form : ExtraCoats.catalog().get("squirrel")) {
            kit.coat = form;
            for (boolean baby : new boolean[]{false, true, false}) {
                kit.isBaby = baby;
                assertEquals(texture(baby ? "squirrel_baby" : "squirrel"), squirrels.getTextureLocation(kit));
                assertEquals(form, kit.coat);
            }
        }
        for (String form : ExtraCoats.catalog().get("sea_otter")) {
            pup.coat = form;
            for (boolean baby : new boolean[]{false, true, false}) {
                pup.isBaby = baby;
                assertEquals(texture(baby ? "sea_otter_pup" : "sea_otter"), otters.getTextureLocation(pup));
                assertEquals(form, pup.coat);
            }
        }
        for (String form : ExtraCoats.catalog().get("capybara")) {
            capy.coat = form;
            for (boolean baby : new boolean[]{false, true, false}) {
                capy.isBaby = baby;
                assertEquals(texture("capybara"), capybaras.getTextureLocation(capy));
                assertEquals(form, capy.coat);
            }
        }
    }

    @Test void onlyActiveSlotsResolveToPaintedBodies() {
        ExtraCoats.catalog().forEach((species, forms) -> {
            for (String form : List.of("base", "warm", "pale", "shiny", "unknown")) {
                var palette = WildlifeMorphs.skinPalette(species, form);
                if (form.equals("base") || !forms.contains(form)) {
                    assertNull(palette, species + "." + form);
                    assertNull(MorphTextures.paintedId(texture(species), palette));
                } else {
                    assertNotNull(palette, species + "." + form);
                    assertEquals(design(species, form), palette.design());
                    assertNull(MorphTextures.paintedId(
                            Identifier.withDefaultNamespace("textures/entity/" + species + ".png"), palette));
                }
            }
        });
    }

    @Test void everyCoatHasMatchingUvsDistinctFurAndUnchangedEyesAndProps() throws IOException {
        // Include both ages in the same set so an adult copied onto its pup cannot pass.
        var unique = new HashSet<IntBuffer>();
        for (String stem : List.of("squirrel", "squirrel_baby", "sea_otter", "sea_otter_pup", "capybara")) {
            boolean otter = stem.startsWith("sea_otter");
            String species = otter ? "sea_otter" : stem.startsWith("squirrel") ? "squirrel" : "capybara";
            int eye = switch (species) {
                case "squirrel" -> 0xff171416;
                case "sea_otter" -> 0xff130f12;
                default -> 0xff141012;
            };
            var source = texture(stem);
            var base = load(source);
            int w = base.getWidth(), h = base.getHeight();
            assertEquals(128, w, stem);
            assertEquals(species.equals("squirrel") ? 32 : 64, h, stem);
            for (String form : ExtraCoats.catalog().get(species)) {
                var palette = WildlifeMorphs.skinPalette(species, form);
                var painted = MorphTextures.paintedId(source, palette);
                if (form.equals("base")) {
                    assertNull(painted, stem);
                } else {
                    assertEquals(Identifier.fromNamespaceAndPath("realistic_worldgen",
                            "textures/coat/" + design(species, form) + "/" + stem + ".png"), painted);
                }
                var id = painted == null ? source : painted;
                var skin = load(id);
                assertEquals(w, skin.getWidth(), id.toString());
                assertEquals(h, skin.getHeight(), id.toString());
                var visible = IntBuffer.allocate(w * h);
                int props = 0, eyes = 0, changed = 0;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int before = base.getRGB(x, y), after = skin.getRGB(x, y);
                    assertEquals(before >>> 24, after >>> 24);
                    if ((before >>> 24) == 0) continue;
                    visible.put(y * w + x, after);
                    if (otter && (y >= 31 || (y >= 27 && x >= 116))) {
                        assertEquals(before, after);
                        props++;
                    } else if (before == eye) {
                        assertEquals(eye, after);
                        eyes++;
                    } else if (before != after) changed++;
                }
                assertTrue(unique.add(visible), id.toString());
                assertEquals(otter ? 500 : 0, props, id.toString());
                assertTrue(eyes >= 2, id.toString());
                if (!form.equals("base")) assertTrue(changed > 1000, id.toString());
            }
        }
    }

    private static String design(String species, String form) {
        return form.equals("shiny") ? species : species + "." + form;
    }

    private static Identifier texture(String stem) {
        return Identifier.fromNamespaceAndPath("realistic_worldgen", "textures/entity/" + stem + ".png");
    }

    private static BufferedImage load(Identifier id) throws IOException {
        var url = ExtraCoatTextureTests.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
        assertNotNull(url, id.toString());
        var image = ImageIO.read(url);
        assertNotNull(image, id.toString());
        return image;
    }
}
