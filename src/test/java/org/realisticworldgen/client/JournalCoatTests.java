package org.realisticworldgen.client;

import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import net.minecraft.client.renderer.entity.ParrotRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.animal.parrot.Parrot;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.DwarfChameleon;
import org.realisticworldgen.fabric.fauna.FieldMarks;
import org.realisticworldgen.fabric.fauna.RarePattern;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.WildlifePages;

import static org.junit.jupiter.api.Assertions.*;

class JournalCoatTests {
    private static final Path TABLE = Path.of("art", "0.62.106", "field-coats", "sheets.tsv");

    // Original rare skins are selected by the renderer directly, without a paint layer.
    private static final Map<String, String> BESPOKE = Map.of(
            "beaver", "beaver_piebald", "frostling", "frostling_rose",
            "jaguar", "jaguar_black", "maned_wolf", "maned_wolf_black",
            "opossum", "opossum_cinnamon", "plains_zebra", "plains_zebra_spotted",
            "tapir", "tapir_piebald", "yak", "yak_golden");

    @BeforeAll static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static BufferedImage open(Identifier id) throws IOException {
        try (var stream = JournalCoatTests.class.getResourceAsStream("/assets/" + id.getNamespace() + "/" + id.getPath())) {
            assertNotNull(stream, id::toString);
            var image = ImageIO.read(stream);
            assertNotNull(image, id::toString);
            return image;
        }
    }

    @Test void zebraForksStayOnBothBarrelSidesAndUseTheirOwnJournalSheet() throws IOException {
        String id = "plains_zebra";
        var source = FaunaStudies.body(id, "base").texture();
        assertEquals(source, FaunaStudies.body(id, "field_a").texture());
        assertEquals("textures/entity/plains_zebra_spotted.png", FaunaStudies.body(id, "shiny").texture().getPath());
        var target = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "field_a"));
        assertEquals("textures/coat/plains_zebra.field_a/plains_zebra.png", target.getPath());
        var base = open(source);
        var fork = open(target);
        var shadow = open(MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "warm")));
        int right = 0, left = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int pixel = fork.getRGB(x, y);
            assertEquals(base.getRGB(x, y) >>> 24, pixel >>> 24);
            if (pixel == base.getRGB(x, y)) continue;
            assertTrue(y >= 22 && y < 31 && (x >= 3 && x < 18 || x >= 34 && x < 49));
            if (pixel != shadow.getRGB(x, y)) {
                if (x < 21) right++;
                else left++;
            }
        }
        assertTrue(right > 30 && left > 30, "distinct from both original looks on each side");
    }

    @Test void eachAnimalHasItsOwnDrawingInTheJournalAndOnItsBody() throws IOException {
        var sheets = new HashSet<Identifier>();
        var designs = new HashSet<String>();
        for (String line : Files.readAllLines(TABLE)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            var row = line.split("\t");
            var src = Identifier.parse(row[2]);
            var palette = WildlifeMorphs.skinPalette(row[0], row[1]);
            assertNotNull(palette, line);
            var id = MorphTextures.paintedId(src, palette);
            assertNotNull(id, line);
            assertEquals("realistic_worldgen", id.getNamespace());
            assertEquals("textures/coat/" + palette.design() + "/" +
                    src.getPath().substring(src.getPath().lastIndexOf('/') + 1), id.getPath());
            assertTrue(sheets.add(id), line);
            designs.add(palette.design());
            var art = open(id);
            int width = art.getWidth(), height = art.getHeight();
            assertEquals(Integer.parseInt(row[3]), width, line);
            assertEquals(Integer.parseInt(row[4]), height, line);
            boolean overlay = src.getNamespace().equals("minecraft");
            assertEquals(row[0].startsWith("minecraft_"), overlay, line);
            var original = open(src);
            // The fish extends the dyed pattern into gaps above the opaque body on a separate layer.
            boolean bar = ClownfishLayer.DESIGN.equals(palette.design());
            if (bar) assertEquals(ClownfishLayer.PATTERN, src);
            var fishBody = bar ? open(ClownfishLayer.BODY) : null;
            assertEquals(width, original.getWidth(), line);
            assertEquals(height, original.getHeight(), line);
            boolean emptySpace = false, hasPaint = false, changed = false;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int pixel = art.getRGB(x,y);
                if ((pixel >>> 24) == 0) emptySpace = true;
                else hasPaint = true;
                // FrogModel.croaking_body is a 7x2x3 box at (26,5), tongue a 4x0x7 plane at (17,13).
                if ("minecraft_frog".equals(row[0]) && ((x >= 29 && x < 43 && y >= 5 && y < 8)
                        || (x >= 26 && x < 46 && y >= 8 && y < 10)
                        || (x >= 24 && x < 32 && y >= 13 && y < 20))) {
                    assertEquals(0, pixel >>> 24, "throat or tongue painted at " + x + "," + y);
                }
                if ("minecraft_turtle".equals(row[0]) && (pixel >>> 24) != 0) {
                    // AdultTurtleModel body.0 upper shell and rim only. Exclude the underside and egg belly.
                    boolean rim = y >= 37 && y < 43 && x >= 13 && x < 51;
                    boolean shell = y >= 43 && y < 63 && ((x >= 7 && x < 13) || (x >= 32 && x < 57));
                    assertTrue(rim || shell, "Outside adult shell at " + x + "," + y);
                }
                if ("minecraft_mule".equals(row[0]) && (pixel >>> 24) != 0) {
                    // Body top, sides and rump. Keep chest, tail, head, legs and underside native.
                    boolean foal = src.getPath().endsWith("/mule_baby.png");
                    boolean top = foal ? y >= 13 && y < 27 && x >= 14 && x < 22
                            : y >= 32 && y < 54 && x >= 22 && x < 32;
                    boolean walls = foal ? y >= 27 && y < 33 && (x < 14 || (x >= 22 && x < 44))
                            : y >= 54 && y < 64 && (x < 22 || x >= 32);
                    assertTrue(top || walls, "Outside mule body at " + x + "," + y);
                }
                if ("tiger".equals(row[0]) && "field_a".equals(row[1]) && pixel != original.getRGB(x,y)) {
                    boolean cub = src.getPath().contains("_young");
                    boolean side = cub ? y >= 8 && y < 11 && (x < 8 || x >= 13 && x < 21)
                            : y >= 7 && y < 13 && (x >= 34 && x < 41 || x >= 50 && x < 57);
                    assertTrue(side, "Outside split flank panels at " + x + "," + y + " in " + id);
                }
                int base = original.getRGB(x,y);
                if (bar && (pixel >>> 24) != 0) {
                    assertEquals(0, base >>> 24, "Overlap with the native band at " + x + "," + y);
                    assertEquals(255, fishBody.getRGB(x, y) >>> 24);
                    assertTrue((y == 6 && (x == 2 || x == 11)) || (y == 2 && x >= 6 && x <= 9), line);
                    changed = true;
                    continue;
                }
                int result = overlay ? CoatPaint.stamp(base, base, pixel) : pixel;
                if ((base >>> 24) != (result >>> 24)) fail("Cutout changed at " + x + "," + y + " in " + id);
                if ((result >>> 24) != 0 && result != base) changed = true;
            }
            assertTrue(hasPaint, line);
            if (overlay) assertTrue(emptySpace, line);
            assertTrue(changed, line);
        }

        // A seven-armed body needs a new silhouette. Its full sprite strip lives outside the
        // brush table, whose overlays must preserve every pixel of the original cutout.
        var star = MorphTextures.paintedId(FaunaStudies.body("starfish", "shiny").texture(),
                WildlifeMorphs.skinPalette("starfish", "shiny"));
        assertEquals(Identifier.parse("realistic_worldgen:textures/coat/starfish/starfish_ochre_purple.png"), star);
        assertTrue(sheets.add(star));
        assertTrue(designs.add("starfish"));
        assertEquals(16, open(star).getWidth());

        // These five complete skins also have their own source files outside the overlay table.
        for (var pair : rareMammalSources().entrySet()) {
            String species = pair.getKey();
            var rare = WildlifeMorphs.skinPalette(species, "shiny");
            assertTrue(designs.add(species));
            for (var nativeSkin : pair.getValue()) {
                var painted = MorphTextures.paintedId(nativeSkin, rare);
                assertTrue(sheets.add(painted), nativeSkin::toString);
                var body = open(nativeSkin);
                var drawing = open(painted);
                assertEquals(body.getWidth(), drawing.getWidth());
                assertEquals(body.getHeight(), drawing.getHeight());
            }
        }

        var unbanded = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/seahorse.field_a/")).toList();
        assertEquals(Set.of("textures/coat/seahorse.field_a/yellow.png",
                "textures/coat/seahorse.field_a/yellow_bright.png"), Set.copyOf(unbanded));

        var muleSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_mule.real_a/")).toList();
        assertEquals(Set.of("textures/coat/minecraft_mule.real_a/mule.png",
                "textures/coat/minecraft_mule.real_a/mule_baby.png"), Set.copyOf(muleSheets));

        var traderSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_trader_llama.")).toList();
        assertEquals(Set.of("textures/coat/minecraft_trader_llama.real_a/llama_brown.png",
                "textures/coat/minecraft_trader_llama.real_a/llama_brown_baby.png",
                "textures/coat/minecraft_trader_llama.real_b/llama_brown.png",
                "textures/coat/minecraft_trader_llama.real_b/llama_brown_baby.png"), Set.copyOf(traderSheets));

        var turtleSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_turtle.real_a/")).toList();
        assertEquals(java.util.List.of("textures/coat/minecraft_turtle.real_a/turtle.png"), turtleSheets);

        var frogSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_frog.real_a/")).toList();
        assertEquals(java.util.List.of("textures/coat/minecraft_frog.real_a/frog_temperate.png"), frogSheets);

        var split = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/tiger.field_a/")).toList();
        assertEquals(Set.of("textures/coat/tiger.field_a/tiger.png", "textures/coat/tiger.field_a/tiger_asleep.png",
                "textures/coat/tiger.field_a/tiger_young.png", "textures/coat/tiger.field_a/tiger_young_asleep.png"),
                Set.copyOf(split));
        var horseSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_horse.")).toList();
        assertEquals(Set.of("textures/coat/minecraft_horse.real_a/horse_brown.png",
                "textures/coat/minecraft_horse.real_a/horse_brown_baby.png",
                "textures/coat/minecraft_horse.real_b/horse_brown.png",
                "textures/coat/minecraft_horse.real_b/horse_brown_baby.png"), Set.copyOf(horseSheets));

        var primary = new HashSet<Identifier>();
        var selectedDesigns = new HashSet<String>();
        var direct = new HashSet<String>();
        var preview = new VanillaFaunaPreview();
        for (var e : WildlifeMorphs.forms().entrySet()) for (var form : e.getValue()) {
            String species = e.getKey();
            String key = species + "." + form;
            boolean vanilla = species.startsWith("minecraft_");
            boolean rare = form.equals("shiny");
            boolean extra = rare || (vanilla ? form.equals("real_a") || form.equals("real_b")
                    : form.equals("warm") || form.equals("pale") || key.equals("dwarf_chameleon.field_a")
                    || key.equals("bearded_vulture.field_a") || key.equals("bison.field_a")
                    || key.equals("white_rhinoceros.field_a") || key.equals("crab.field_a") || key.equals("secretarybird.field_a") || key.equals("sugar_glider.field_a") || key.equals("red_kangaroo.field_a") || key.equals("mole.field_a") || key.equals("snowshoe_hare.field_a") || key.equals("wandering_albatross.field_a") || key.equals("bluegill.field_a")
                    || key.equals("platypus.field_a") || key.equals("thorny_devil.field_a")
                    || key.equals("burrowing_owl.field_a")
                    || key.equals("red_deer.field_a")
                    || key.equals("red_panda.field_a") || key.equals("tiger.field_a") || key.equals("seahorse.field_a")
                    || key.equals("ptarmigan.field_a") || key.equals("pupfish.field_a")
                    || key.equals("aardvark.field_a") || key.equals("crested_porcupine.field_a") || key.equals("brook_trout.field_a")
                    || key.equals("saiga.field_a")
                    || key.equals("sable.field_a") || key.equals("maned_wolf.field_a")
                    || key.equals("hedgehog.field_a")
                    || key.equals("common_basilisk.field_a")
                    || key.equals("duck.field_a")
                    || key.equals("mudskipper.field_a")
                    || key.equals("oilbird.field_a")
                    || key.equals("catfish.field_a")
                    || key.equals("reef_shark.field_a")
                    || key.equals("oarfish.field_a")
                    || key.equals("elephant.field_a")
                    || key.equals("peacock_mantis_shrimp.field_a")
                    || key.equals("snow_monkey.field_a")
                    || key.equals("glass_frog.field_a")
                    || key.equals("gorilla.field_a")
                    || key.equals("canary.field_a")
                    || key.equals("desert_tortoise.field_a")
                    || key.equals("alligator_snapping_turtle.field_a")
                    || key.equals("shoebill.field_a")
                    || key.equals("ibex.field_a")
                    || key.equals("komodo_dragon.field_a") || key.equals("mountain_goat.field_a")
                    || key.equals("superb_lyrebird.field_a")
                    || key.equals("spotted_garden_eel.field_a") || key.equals("ocean_sunfish.field_a")
                    || key.equals("gemsbok.field_a") || key.equals("greater_roadrunner.field_a")
                    || key.equals("plains_zebra.field_a") || key.equals("springbok.field_a")
                    || key.equals("stoat.field_a")
                    || key.equals("lion.field_a") || key.equals("marmot.field_a") || key.equals("narwhal.field_a") || key.equals("gharial.field_a") || key.equals("snowy_owl.field_a")
                    || key.equals("hippo.field_a") || key.equals("reindeer.field_a"));
            var marks = FieldMarks.get(species, form);
            var ink = WildlifeMorphs.skinPalette(species, form);
            assertEquals(extra, marks != null, key);
            if (extra) {
                assertFalse(marks.label().isBlank(), key);
                assertEquals(marks.label(), WildlifeMorphs.label(species, form), key);
                if (rare && BESPOKE.containsKey(species)) {
                    assertNull(ink, key);
                    assertTrue(direct.add(species), key);
                } else {
                    assertNotNull(ink, key);
                    assertEquals(rare ? species : key, ink.design(), key);
                    assertTrue(designs.contains(ink.design()), key);
                    assertTrue(selectedDesigns.add(ink.design()), key);
                    if (rare) assertEquals(marks.label(), RarePattern.get(species).label(), key);
                }
            } else {
                assertNull(ink, key);
                assertNull(WildlifeMorphs.palette(species, form), key);
                if (!form.equals("base")) assertNull(WildlifeMorphs.label(species, form), key);
            }
            if (vanilla) {
                var choice = preview.select(species, form);
                assertNotNull(choice, key);
                assertEquals(extra ? marks.host() : form, choice.variant(), key);
                assertTrue(e.getValue().contains(choice.variant()), key);
                assertNull(FieldMarks.get(species, choice.variant()), key);
                assertEquals(ink, choice.palette(), key);
                assertNull(FaunaStudies.body(species, form), key);
                continue;
            }
            var body = FaunaStudies.body(species, form);
            assertNotNull(body, key);
            var src = body.texture();
            assertTrue(src.getPath().startsWith("textures/entity/"), key);
            if (rare && BESPOKE.containsKey(species)) {
                assertEquals("realistic_worldgen:textures/entity/" + BESPOKE.get(species) + ".png", src.toString(), key);
            }
            var id = ink == null ? src : MorphTextures.paintedId(src, ink);
            assertTrue(primary.add(id), key);
            if (ink != null) assertTrue(sheets.contains(id), key);
            else {
                assertSame(src, MorphTextures.apply(src, null), key);
                open(id);
            }
        }
        assertEquals(BESPOKE.keySet(), direct);
        assertEquals(designs, selectedDesigns);
    }

    @Test void oilbirdSpotsFollowTheOuterWingsNapeAndTail() throws IOException {
        var ink = WildlifeMorphs.skinPalette("oilbird", "field_a");
        var host = FaunaStudies.body("oilbird", "base").texture();
        assertEquals(OilbirdModel.SKIN, host);
        assertEquals(host, FaunaStudies.body("oilbird", "field_a").texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/oilbird.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(host.getPath()), ink));
        var target = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/oilbird.field_a/oilbird.png", target.toString());
        var base = open(host);
        var painted = open(target);
        assertEquals(64, painted.getWidth());
        assertEquals(64, painted.getHeight());
        int[][] faces = {
            {24,7,7,3}, {48,7,7,3}, {5,11,5,2}, {15,16,5,1},
            {26,11,4,5}, {30,11,4,5}, {20,17,5,1}, {31,17,5,1}
        };
        int[] changed = new int[faces.length];
        int count = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x, y), after = painted.getRGB(x, y);
            if (before != after) count++;
            for (int i = 0; i < faces.length; i++) {
                int[] f = faces[i];
                if (x < f[0] || x >= f[0] + f[2] || y < f[1] || y >= f[1] + f[3]) continue;
                if (i < 2) {
                    // The distal pair sits one row forward. The UVs run opposite ways.
                    boolean spot = y == 9 && (x == 24 || x == 26 || x == 52 || x == 54)
                            || y == 8 && (x == 28 || x == 30 || x == 49 || x == 51);
                    assertEquals(spot, (after >> 8 & 255) >= 185, "cream spot at " + x + "," + y);
                }
                if (before != after) changed[i]++;
            }
            assertEquals(before >>> 24, after >>> 24);
        }
        assertArrayEquals(new int[]{19,17,7,5,16,13,5,5}, changed);
        assertEquals(87, count, "all changes lie in those eight regions");
    }

    @Test void aardvarkWhiteTipStaysOnBothPartsOfTheTail() throws IOException {
        String id = "aardvark";
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/aardvark.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/aardvark.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(host.getPath()), ink));
        var target = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/aardvark.field_a/aardvark.png", target.toString());
        var base = open(host);
        var painted = open(target);
        assertEquals(64, painted.getWidth());
        assertEquals(64, painted.getHeight());
        // Top, underside, two flanks and cap for each articulated tail box.
        int[][] faces = {
            {49,33,3,7}, {52,33,3,7}, {42,40,7,3}, {52,40,7,3}, {59,40,3,3},
            {7,44,2,7}, {9,44,2,7}, {0,51,7,2}, {9,51,7,2}, {16,51,2,2}
        };
        int[] changed = new int[faces.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x, y), after = painted.getRGB(x, y);
            if (after == before) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            int count = 0;
            for (int i = 0; i < faces.length; i++) {
                int[] face = faces[i];
                if (x >= face[0] && x < face[0] + face[2] && y >= face[1] && y < face[1] + face[3]) {
                    changed[i]++;
                    count++;
                }
            }
            assertEquals(1, count, "tail UV at " + x + "," + y);
        }
        assertArrayEquals(new int[]{18,12,12,13,8,10,14,12,11,4}, changed);
    }

    @Test void porcupineStripeFollowsTheRumpAndBothFacesOfTheQuillFan() throws IOException {
        String id = "crested_porcupine";
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("Dark rump stripe", WildlifeMorphs.label(id, "field_a"));
        assertEquals("realistic_worldgen:textures/entity/crested_porcupine.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        var target = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/crested_porcupine.field_a/crested_porcupine.png",
                target.toString());
        assertNull(MorphTextures.paintedId(net.minecraft.resources.Identifier.fromNamespaceAndPath(
                "other", host.getPath()), ink));
        assertNull(MorphTextures.paintedId(SaigaRenderer.SUMMER, ink));
        var base = open(host);
        var stripe = open(target);
        assertEquals(128, stripe.getWidth());
        assertEquals(64, stripe.getHeight());
        int[] edits = new int[4];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = stripe.getRGB(x, y);
            if (after == before) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x >= 94 && x <= 97 && y >= 1 && y <= 9) edits[0]++;
            else if (x >= 100 && x <= 103 && y >= 1 && y <= 8) edits[1]++;
            else if (x >= 12 && x <= 14 && y <= 5) edits[2]++;
            else if (x >= 29 && x <= 31 && y >= 10 && y <= 12) edits[3]++;
            else fail("outside the rump midline at " + x + "," + y);
        }
        assertArrayEquals(new int[]{26, 20, 14, 6}, edits);
    }

    @Test void narrowBackStripeIsConfinedToTheAdultSummerSaiga() throws IOException {
        var palette = WildlifeMorphs.skinPalette("saiga", "field_a");
        var source = SaigaRenderer.SUMMER;
        assertEquals("Narrow back stripe", WildlifeMorphs.label("saiga", "field_a"));
        assertEquals(source, FaunaStudies.body("saiga", "base").texture());
        assertEquals(source, FaunaStudies.body("saiga", "field_a").texture());
        var ink = MorphTextures.paintedId(source, palette);
        assertEquals("realistic_worldgen:textures/coat/saiga.field_a/saiga.png", ink.toString());
        for (var hidden : Set.of(SaigaRenderer.LAMB, SaigaRenderer.WINTER)) {
            assertNotNull(open(hidden));
            assertNull(MorphTextures.paintedId(hidden, palette));
            assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/saiga.field_a/"
                    + hidden.getPath().substring(hidden.getPath().lastIndexOf('/') + 1)));
        }
        assertNull(MorphTextures.paintedId(net.minecraft.resources.Identifier.fromNamespaceAndPath(
                "other", source.getPath()), palette));
        var original = open(source);
        var changed = open(ink);
        assertEquals(128, changed.getWidth());
        assertEquals(128, changed.getHeight());
        int rump = 0, spine = 0;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = original.getRGB(x, y), after = changed.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            assertTrue(x >= 28 && x <= 31 && y < 20, "outside the dorsal midline at " + x + "," + y);
            if (y < 10) rump++;
            else spine++;
        }
        assertEquals(24, rump);
        assertEquals(18, spine);
    }

    @Test void darkMottlingFitsOnlyTheAdultSummerPtarmigansUpperBody() throws IOException {
        var ink = WildlifeMorphs.skinPalette("ptarmigan", "field_a");
        var summer = PtarmiganRenderer.textureFor(0, false);
        assertEquals("Dark mottling", WildlifeMorphs.label("ptarmigan", "field_a"));
        assertEquals(summer, FaunaStudies.body("ptarmigan", "base").texture());
        assertEquals(summer, FaunaStudies.body("ptarmigan", "field_a").texture());
        var drawing = MorphTextures.paintedId(summer, ink);
        assertEquals("realistic_worldgen:textures/coat/ptarmigan.field_a/ptarmigan.png", drawing.toString());
        for (var other : Set.of(PtarmiganRenderer.textureFor(1, false), PtarmiganRenderer.textureFor(2, false),
                PtarmiganRenderer.textureFor(0, true))) {
            assertNotEquals(summer, other);
            assertNotNull(open(other));
            assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/ptarmigan.field_a/"
                    + other.getPath().substring(other.getPath().lastIndexOf('/') + 1)));
        }
        var original = open(summer);
        var changed = open(drawing);
        // Top and upper walls only, in the order saddle, breast and rump. No wings, head, feet or tail.
        int[][] faces = {{5,0,6,5}, {0,5,5,3}, {11,5,5,3}, {16,5,6,3}, {27,0,5,3}, {27,3,5,2},
                {24,3,3,2}, {32,3,3,2}, {43,1,5,2}, {40,3,3,2}, {48,3,3,2}, {51,4,5,1}};
        int[] marks = new int[faces.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = original.getRGB(x,y), after = changed.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean inside = false;
            for (int i = 0; i < faces.length; i++) {
                var area = faces[i];
                if (x >= area[0] && x < area[0]+area[2] && y >= area[1] && y < area[1]+area[3]) {
                    marks[i]++;
                    inside = true;
                }
            }
            assertTrue(inside, "outside adult summer plumage at " + x + "," + y);
        }
        for (int face : marks) assertTrue(face > 0);
        assertEquals(original.getRGB(3,7), changed.getRGB(3,7), "left wing line");
        assertEquals(original.getRGB(12,7), changed.getRGB(12,7), "right wing line");
    }

    @Test void channelCatfishSpotsStayOnUpperTrunkFacesAndLeavePiebaldAlone() throws IOException {
        var nativeSkin = CatfishRenderer.TEXTURE;
        var spots = WildlifeMorphs.skinPalette("catfish", "field_a");
        var drawn = MorphTextures.paintedId(nativeSkin, spots);
        assertEquals("textures/coat/catfish.field_a/catfish.png", drawn.getPath());
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", nativeSkin.getPath()), spots));
        assertNull(MorphTextures.paintedId(nativeSkin.withPath("textures/entity/catfish.png"), spots));
        assertEquals("textures/coat/catfish/catfish.png",
                MorphTextures.paintedId(nativeSkin, WildlifeMorphs.skinPalette("catfish", "shiny")).getPath());
        var original = open(nativeSkin);
        var marked = open(drawn);
        assertEquals(32, marked.getWidth());
        assertEquals(64, marked.getHeight());
        var ink = new HashSet<Integer>();
        for (int y = 0; y < 64; y++) for (int x = 0; x < 32; x++) {
            int before = original.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            assertTrue((after & 255) <= 71);
            ink.add(y * 32 + x);
        }
        // UV cells from the two tops and the four flanks in spots.art.
        assertEquals(Set.of(1 * 32 + 9, 4 * 32 + 11, 6 * 32 + 9,
                8 * 32 + 2, 8 * 32 + 5, 9 * 32 + 7, 10 * 32 + 2,
                8 * 32 + 17, 9 * 32 + 15, 9 * 32 + 20, 10 * 32 + 17,
                33 * 32 + 7, 38 * 32 + 1, 39 * 32 + 3, 38 * 32 + 11, 39 * 32 + 13), ink);
    }

    @Test void reefSharkCapOnlyChangesTheTwoFacesOfTheAdultFirstDorsal() throws IOException {
        var cap = WildlifeMorphs.skinPalette("reef_shark", "field_a");
        var piebald = WildlifeMorphs.skinPalette("reef_shark", "shiny");
        var skin = ReefSharkRenderer.TEXTURE;
        assertNull(MorphTextures.paintedId(ReefSharkRenderer.PUP_TEXTURE, cap));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", skin.getPath()), cap));
        assertNull(MorphTextures.paintedId(skin.withPath("textures/entity/reef_shark.png"), cap));
        for (var act : org.realisticworldgen.fabric.fauna.ReefShark.Act.values()) {
            assertEquals(ReefSharkRenderer.PUP_TEXTURE, ReefSharkRenderer.textureOf(true, act));
            var host = ReefSharkRenderer.textureOf(false, act);
            assertNotNull(MorphTextures.paintedId(host, cap), act::name);
        }
        for (var host : java.util.List.of(skin, ReefSharkRenderer.STRIKE_TEXTURE, ReefSharkRenderer.PUP_TEXTURE)) {
            var filename = host.getPath().substring(host.getPath().lastIndexOf('/') + 1);
            assertEquals("textures/coat/reef_shark/" + filename, MorphTextures.paintedId(host, piebald).getPath());
            if (host.equals(ReefSharkRenderer.PUP_TEXTURE)) continue;
            var drawn = MorphTextures.paintedId(host, cap);
            assertEquals("textures/coat/reef_shark.field_a/" + filename, drawn.getPath());
            var nativeSkin = open(host);
            var marked = open(drawn);
            assertEquals(64, marked.getWidth());
            assertEquals(32, marked.getHeight());
            int changed = 0;
            int[] dark = new int[2];
            for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
                int before = nativeSkin.getRGB(x, y), after = marked.getRGB(x, y);
                if (before == after) continue;
                assertTrue(x >= 30 && x < 40 && y >= 17 && y < 20);
                assertEquals(255, before >>> 24);
                assertEquals(255, after >>> 24);
                if ((after >> 8 & 255) < 65) dark[x < 35 ? 0 : 1]++;
                changed++;
            }
            assertEquals(20, changed);
            assertArrayEquals(new int[]{4, 5}, dark);
        }
    }

    @Test void brookTroutMarblingStaysAboveTheRedAndBlueSpots() throws IOException {
        String id = "brook_trout";
        var source = BrookTroutRenderer.SKIN;
        for (var form : WildlifeMorphs.forms().get(id)) assertEquals(source, FaunaStudies.body(id, form).texture());
        var ink = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "field_a"));
        assertEquals("textures/coat/brook_trout.field_a/brook_trout.png", ink.getPath());
        assertEquals("textures/coat/brook_trout/brook_trout.png",
                MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "shiny")).getPath());
        var base = open(source);
        var marked = open(ink);
        int changed = 0;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 32; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean back = x >= 4 && (y < 4 && x <= 6 || y >= 8 && y < 12 && x <= 5);
            boolean shoulder = (x < 4 || x >= 7 && x <= 10)
                    && (y == 4 || y == 5 && (x == 0 || x == 3 || x == 7 || x == 10));
            boolean rear = y == 12 && (x >= 1 && x <= 3 || x == 6 || x == 7 || x == 9);
            assertTrue(back || shoulder || rear, "off the upper flanks and back at " + x + "," + y);
            changed++;
        }
        assertEquals(38, changed);
    }

    @Test void stripedSableKeepsBothEyesAndItsDistinctJournalSheet() throws IOException {
        var source = FaunaStudies.body("sable", "base").texture();
        assertEquals(SableRenderer.TEXTURE, source);
        assertEquals(source, FaunaStudies.body("sable", "field_a").texture());
        assertEquals(source, FaunaStudies.body("sable", "shiny").texture());
        var ink = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette("sable", "field_a"));
        assertEquals("realistic_worldgen:textures/coat/sable.field_a/sable.png", ink.toString());
        assertEquals("textures/coat/sable/sable.png",
                MorphTextures.paintedId(source, WildlifeMorphs.skinPalette("sable", "shiny")).getPath());
        var base = open(source);
        var buff = open(ink);
        int opaque = 0;
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            int original = base.getRGB(x, y), pixel = buff.getRGB(x, y);
            assertEquals(original >>> 24, pixel >>> 24);
            if ((pixel >>> 24) != 0) opaque++;
            if ((original >>> 24) != 0 && Math.max(original >> 16 & 255,
                    Math.max(original >> 8 & 255, original & 255)) <= 24) assertEquals(original, pixel);
        }
        assertEquals(700, opaque);
        for (int x : new int[]{37, 38, 42, 43}) {
            assertEquals(base.getRGB(x, 5), buff.getRGB(x, 5));
            assertEquals(base.getRGB(x, 6), buff.getRGB(x, 6));
            assertTrue((buff.getRGB(x, 7) >> 16 & 255) > 180);
        }
        for (int y = 0; y < 10; y++) {
            int spine = buff.getRGB(14, y) >> 16 & 255;
            for (int side : new int[]{12, 16}) assertTrue(spine < (buff.getRGB(side, y) >> 16 & 255));
        }
        assertEquals(0xffe5ab51, buff.getRGB(19, 10));
        assertEquals(0xffd7b984, buff.getRGB(3, 13));
    }

    @Test void hedgehogBrowAndQuillsUseOneNativeSheetWithTheOriginalEyes() throws IOException {
        var base = FaunaStudies.body("hedgehog", "base").texture();
        assertEquals(HedgehogRenderer.TEXTURE, base);
        assertEquals(base, FaunaStudies.body("hedgehog", "field_a").texture());
        var target = MorphTextures.paintedId(base, WildlifeMorphs.skinPalette("hedgehog", "field_a"));
        assertEquals("realistic_worldgen:textures/coat/hedgehog.field_a/hedgehog.png", target.toString());
        var original = open(base);
        var brow = open(target);
        assertEquals(64, brow.getWidth());
        assertEquals(64, brow.getHeight());
        int changed = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = original.getRGB(x,y), after = brow.getRGB(x,y);
            assertEquals(before >>> 24, after >>> 24);
            if (before == after) continue;
            changed++;
            assertTrue(y < 53, "feet, ears, tail and nose stay original");
        }
        assertTrue(changed > 400);
        for (int x : new int[]{5,6,13,14}) for (int y : new int[]{41,42})
            assertEquals(original.getRGB(x,y), brow.getRGB(x,y));
        assertEquals(0xff493323, brow.getRGB(9,35)); // brow
        assertEquals(0xff6c503d, brow.getRGB(7,42)); // inner cheek
        assertEquals(0xff6c503d, brow.getRGB(32,52)); // breast
        // The spine, hood and rump remain visible when the face is tucked.
        for (int[] tip : new int[][]{{12,0},{32,33},{4,45}})
            assertEquals(0xff988d7f, brow.getRGB(tip[0], tip[1]));
    }

    @Test void streaksStopAboveTheRoadrunnersBuffBelly() throws IOException {
        String id = "greater_roadrunner";
        var source = FaunaStudies.body(id, "base").texture();
        assertEquals("textures/entity/greater_roadrunner.png", source.getPath());
        assertEquals(source, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Streaked breast", WildlifeMorphs.label(id, "field_a"));
        var target = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "field_a"));
        assertEquals("textures/coat/greater_roadrunner.field_a/greater_roadrunner.png", target.getPath());
        var base = open(source);
        var marked = open(target);
        // Right, front and left faces of the neck, then the upper four rows of the breast.
        int[][] faces = {{0,31,3,7}, {3,31,3,7}, {6,31,3,7}, {7,10,3,4}, {10,10,5,4}, {15,10,3,4}};
        int[] changed = new int[faces.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean onFace = false;
            for (int i = 0; i < faces.length; i++) {
                int[] f = faces[i];
                if (x >= f[0] && x < f[0] + f[2] && y >= f[1] && y < f[1] + f[3]) {
                    changed[i]++;
                    onFace = true;
                }
            }
            assertTrue(onFace, "Unexpected paint at " + x + "," + y);
        }
        for (int count : changed) assertTrue(count > 0, "Each neck and breast face needs ink");
    }

    @Test void platypusMottlingStopsAtTheLowerBillSeam() throws IOException {
        var host = FaunaStudies.body("platypus", "base").texture();
        assertEquals("realistic_worldgen:textures/entity/platypus.png", host.toString());
        assertEquals(host, FaunaStudies.body("platypus", "field_a").texture());
        assertEquals("Mottled lower bill", WildlifeMorphs.label("platypus", "field_a"));
        var ink = WildlifeMorphs.skinPalette("platypus", "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/platypus.png"), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/platypus.field_a/platypus.png", drawn.toString());
        var plain = open(host);
        var marked = open(drawn);
        int changes = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            assertEquals(a >>> 24, b >>> 24);
            // Preserve the dark tip, upper face and rim, throat, and hidden rear of the bill.
            boolean bottom = x >= 10 && x <= 14 && y >= 30 && y <= 33
                    && !(x == 12 && y >= 31 || x == 11 && y == 33);
            boolean rim = y == 35 && x >= 1 && x <= 13 && x != 6 && x != 7;
            if (bottom || rim) {
                assertEquals(255, b >>> 24);
                assertNotEquals(a, b);
                changes++;
            } else assertEquals(a, b);
        }
        assertEquals(27, changes);
    }

    @Test void brokenBarsUseOnlyTheOlivePupfishBodyInTheJournalAndTheWorld() throws IOException {
        var ink = WildlifeMorphs.skinPalette("pupfish", "field_a");
        var olive = PupfishRenderer.texture(false);
        var blue = PupfishRenderer.texture(true);
        assertEquals(blue, FaunaStudies.body("pupfish", "base").texture());
        assertEquals(olive, FaunaStudies.body("pupfish", "field_a").texture());
        assertNull(MorphTextures.paintedId(blue, ink));
        assertNull(MorphTextures.paintedId(olive.withPath("textures/entity/other/dull.png"), ink));
        var drawing = MorphTextures.paintedId(olive, ink);
        assertEquals("realistic_worldgen:textures/coat/pupfish.field_a/dull.png", drawing.toString());
        var base = open(olive);
        var marked = open(drawing);
        int west = 0, east = 0;
        for (int y = 0; y < 16; y++) for (int x = 0; x < 32; x++) {
            int old = base.getRGB(x, y), now = marked.getRGB(x, y);
            if (old == now) continue;
            assertEquals(255, old >>> 24);
            assertEquals(255, now >>> 24);
            assertTrue(y >= 4 && y <= 6);
            if (x < 4) west++;
            else if (x >= 6 && x < 10) east++;
            else fail("Off flank at " + x + "," + y);
        }
        assertEquals(12, west);
        assertEquals(12, east);
        for (int x : new int[]{1, 8}) {
            assertEquals(0xff30291e, marked.getRGB(x, 5));
            assertEquals(0xffb09f71, marked.getRGB(x, 4));
            assertTrue((marked.getRGB(x, 6) & 255) > 160);
        }
    }

    @Test void strawShoulderCapeIsConfinedToTheNativeAdultForequarter() throws IOException {
        var ink = WildlifeMorphs.skinPalette("bison", "field_a");
        var host = BisonRenderer.skin(false);
        assertEquals("bison.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/bison/bison.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("bison", form).texture());
        assertNull(MorphTextures.paintedId(BisonRenderer.skin(true), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/bison/bison.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/bison.png"), ink));
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/bison.field_a/bison_young.png"));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/bison.field_a/bison.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertArrayEquals(new int[]{0, 34}, BisonModel.pack(BisonModel.ADULT_ROWS, 128, 128).get("fore"));
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        int[] regions = new int[4];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x >= 16 && x < 34 && y >= 34 && y < 49) regions[0]++;
            else if (x < 16 && y >= 50 && y < 65) regions[1]++;
            else if (x >= 34 && x < 50 && y >= 50 && y < 65) regions[2]++;
            else if (x >= 16 && x < 34 && y >= 50 && y < 59) regions[3]++;
            else fail("Outside the adult shoulder cape at " + x + "," + y);
        }
        for (int region : regions) assertTrue(region > 60);
        assertEquals(0xffe5c48a, marked.getRGB(19, 41));
        assertEquals(0xff673f27, marked.getRGB(9, 64));
        assertEquals(0xff673f27, marked.getRGB(42, 64));
    }

    @Test void moleStreakIsConfinedToTheVenterTailTipAndFootFringes() throws IOException {
        var ink = WildlifeMorphs.skinPalette("mole", "field_a");
        var host = MoleRenderer.TEXTURE;
        assertEquals("mole.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/mole/mole.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("mole", form).texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/star_nosed_mole.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/mole/mole.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/mole.png"), ink));
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/mole.field_a/mole_young.png"));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/mole.field_a/mole.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(32, marked.getWidth());
        assertEquals(32, marked.getHeight());
        int[] regions = new int[4];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (y < 3 && x >= 6 && x <= 8) regions[0]++;
            else if (y == 6 && (x == 2 || x == 3) || y == 8 && (x == 0 || x == 4 || x == 5)) regions[1]++;
            else if (y == 6 && (x == 9 || x == 16) || y == 8 && (x == 11 || x == 12 || x == 14 || x == 15)) regions[2]++;
            else if (x >= 4 && x < 6 && y >= 12 && y <= 13 || x < 2 && y >= 16 && y <= 17) regions[3]++;
            else fail("Outside mole markings at " + x + "," + y);
        }
        assertArrayEquals(new int[]{6, 5, 6, 6}, regions);
        assertEquals(0xfff1af5d, marked.getRGB(7, 1));
        assertEquals(0xfffcf4df, marked.getRGB(2, 6));
    }

    @Test void snowshoeBlazeOnlyWrapsTheBrownAdultForehead() throws IOException {
        var ink = WildlifeMorphs.skinPalette("snowshoe_hare", "field_a");
        assertEquals("snowshoe_hare.field_a", ink.design());
        var summer = Identifier.parse("realistic_worldgen:textures/entity/snowshoe_hare/snowshoe_hare.png");
        for (String form : java.util.List.of("base", "field_a"))
            assertEquals(summer, FaunaStudies.body("snowshoe_hare", form).texture());
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:" + summer.getPath()), ink));
        assertNull(MorphTextures.paintedId(summer.withPath("textures/entity/other/snowshoe_hare.png"), ink));
        var patch = java.util.Map.of(3, 0xffb58c63, 34, 0xff956a49, 35, 0xfff6ebd8, 67, 0xffebdcc0, 68, 0xff634430);
        int drawn = 0;
        for (var coat : org.realisticworldgen.planet.season.SeasonCoat.Coat.values())
            for (boolean baby : new boolean[]{false, true}) for (boolean asleep : new boolean[]{false, true}) {
                var source = SnowshoeHareRenderer.textureFor(coat, baby, asleep);
                var target = MorphTextures.paintedId(source, ink);
                String name = SnowshoeHareRenderer.skinName(coat, baby, asleep) + ".png";
                String path = "textures/coat/snowshoe_hare.field_a/" + name;
                if (baby || coat == org.realisticworldgen.planet.season.SeasonCoat.Coat.WINTER) {
                    assertNull(target, name);
                    assertNull(getClass().getResource("/assets/realistic_worldgen/" + path));
                    continue;
                }
                assertEquals("realistic_worldgen:" + path, target.toString());
                var base = open(source);
                var marked = open(target);
                assertEquals(32, marked.getWidth());
                assertEquals(32, marked.getHeight());
                for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                    int before = base.getRGB(x, y), after = marked.getRGB(x, y);
                    assertEquals(before >>> 24, after >>> 24);
                    assertEquals(patch.getOrDefault(y * 32 + x, before).intValue(), after, name);
                }
                assertNotEquals(base.getRGB(3, 2), marked.getRGB(3, 2));
                drawn++;
            }
        assertEquals(4, drawn);
    }

    @Test void redKangarooBandsWrapTheOuterTailOnBothAdultSkins() throws IOException {
        var ink = WildlifeMorphs.skinPalette("red_kangaroo", "field_a");
        assertEquals("red_kangaroo.field_a", ink.design());
        var host = Identifier.parse("realistic_worldgen:textures/entity/red_kangaroo.png");
        for (String form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("red_kangaroo", form).texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/red_kangaroo.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:" + host.getPath()), ink));
        for (var name : java.util.List.of("red_kangaroo.png", "red_kangaroo_blue.png")) {
            var source = host.withPath("textures/entity/" + name);
            var target = MorphTextures.paintedId(source, ink);
            assertEquals("realistic_worldgen:textures/coat/red_kangaroo.field_a/" + name, target.toString());
            var base = open(source);
            var marked = open(target);
            assertEquals(128, marked.getWidth());
            assertEquals(128, marked.getHeight());
            int[] wraps = new int[11];
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
                int before = base.getRGB(x, y), after = marked.getRGB(x, y);
                if (before == after) continue;
                assertEquals(255, before >>> 24);
                assertEquals(255, after >>> 24);
                if (x == 37 && y == 25) continue;
                if (x >= 35 && x <= 38 && y >= 20 && y <= 30) wraps[y - 20]++;
                else if ((y == 31 || y == 32) && x >= 24 && x <= 34) wraps[x - 24]++;
                else if ((y == 31 || y == 32) && x >= 37 && x <= 47) wraps[47 - x]++;
                else fail("Outside distal tail at " + x + "," + y);
            }
            assertArrayEquals(new int[]{0, 0, 8, 0, 8, 0, 8, 0, 8, 0, 0}, wraps);
            assertEquals(0xff795c49, marked.getRGB(37, 25));
        }
    }

    @Test void albatrossWedgesFollowTheUpperCovertsOnly() throws IOException {
        var ink = WildlifeMorphs.skinPalette("wandering_albatross", "field_a");
        assertEquals("wandering_albatross.field_a", ink.design());
        var host = Identifier.parse("realistic_worldgen:textures/entity/wandering_albatross.png");
        for (String form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("wandering_albatross", form).texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/wandering_albatross.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/african_jacana.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:" + host.getPath()), ink));
        var target = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/wandering_albatross.field_a/wandering_albatross.png", target.toString());
        var base = open(host);
        var marked = open(target);
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        int[] wing = new int[4];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            // Dorsal inner wings and the narrow leading faces only.
            // Dark trailing edge, outer primaries and underwings must stay original.
            if (x >= 89 && x < 100 && y >= 1 && y < 7) wing[0]++;
            else if (x >= 7 && x < 18 && y >= 20 && y < 26) wing[1]++;
            else if (x >= 89 && x < 96 && y >= 7 && y < 9) wing[2]++;
            else if (x >= 11 && x < 18 && y >= 26 && y < 28) wing[3]++;
            else fail("outside upperwing " + x + "," + y);
        }
        for (int i = 0; i < 2; i++) {
            assertTrue(wing[i] >= 38 && wing[i] <= 55);
            assertTrue(wing[i + 2] >= 10 && wing[i + 2] <= 14);
        }
        // The pale field runs uninterrupted to the shoulder's front edge.
        for (int i = 0; i < 4; i++) {
            assertTrue((marked.getRGB(92, 4 + i) & 255) >= 200);
            assertTrue((marked.getRGB(15, 23 + i) & 255) >= 200);
        }
        assertTrue((marked.getRGB(99, 4) & 255) < 110);
        assertTrue((marked.getRGB(7, 23) & 255) < 110);
    }

    @Test void bluegillFinRimsFollowBothSidesOfTheMovingFinsOnEachSex() throws IOException {
        String id = "bluegill";
        var source = BluegillRenderer.texture(true);
        assertEquals(source, FaunaStudies.body(id, "base").texture());
        assertEquals(source, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Pale fin rims", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        for (boolean male : new boolean[]{true, false}) {
            var nativeSkin = BluegillRenderer.texture(male);
            var marked = MorphTextures.paintedId(nativeSkin, ink);
            assertEquals("textures/coat/bluegill.field_a/" + (male ? "male.png" : "female.png"), marked.getPath());
            var original = open(nativeSkin);
            var rims = open(marked);
            for (int y = 0; y < 20; y++) for (int x = 0; x < 32; x++) {
                int before = original.getRGB(x, y), after = rims.getRGB(x, y);
                assertEquals(before >>> 24, after >>> 24);
                // Twin faces of two moving planes. The tail edge steps inward at its notch.
                boolean dorsal = y == 5 && x >= 18 && x < 28;
                boolean tail = y >= 10 && y <= 14
                        && (y == 12 ? x == 19 || x == 20 : x == 18 || x == 21);
                if (dorsal || tail) {
                    assertEquals(255, after >>> 24);
                    assertNotEquals(before, after);
                    assertEquals(after, rims.getRGB((dorsal ? 45 : 39) - x, y));
                } else {
                    assertEquals(before, after, "Unexpected mark at " + x + "," + y);
                }
            }
        }
    }

    @Test void vultureCollarFollowsBothCleanAndOchreBreasts() throws IOException {
        String id = "bearded_vulture";
        var clean = FaunaStudies.body(id, "base").texture();
        assertEquals("textures/entity/bearded_vulture.png", clean.getPath());
        assertEquals(clean, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Broken collar", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        var ochre = clean.withPath("textures/entity/bearded_vulture_ochre.png");
        var a = MorphTextures.paintedId(clean, ink);
        var b = MorphTextures.paintedId(ochre, ink);
        assertEquals("textures/coat/bearded_vulture.field_a/bearded_vulture.png", a.getPath());
        assertEquals("textures/coat/bearded_vulture.field_a/bearded_vulture_ochre.png", b.getPath());
        var original = open(clean);
        var stained = open(ochre);
        var plainBand = open(a);
        var rustBand = open(b);
        int near = 0, far = 0, right = 0, left = 0, gap = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int first = plainBand.getRGB(x, y), second = rustBand.getRGB(x, y);
            boolean changed = first != original.getRGB(x, y);
            assertEquals(changed, second != stained.getRGB(x, y));
            if (!changed) {
                if ((x == 17 || x == 18) && y >= 17 && y < 20 && first != second) gap++;
                continue;
            }
            assertEquals(255, first >>> 24);
            assertEquals(original.getRGB(x, y) >>> 24, first >>> 24);
            assertEquals(stained.getRGB(x, y) >>> 24, second >>> 24);
            assertEquals(first, second);
            // The two front feathers stop short of the center. The returns sit on the flanks.
            assertTrue(y >= 16 && y <= 20 && x >= 10 && x <= 25 && x != 17 && x != 18);
            if (x < 14) right++;
            else if (x < 17) near++;
            else if (x < 22) far++;
            else left++;
        }
        assertTrue(near > 0 && far > 0 && right > 0 && left > 0, "both chest halves and both shoulders");
        assertTrue(gap >= 4, "ochre still shows through the break");
    }

    @Test void yellowCentersUseTheMaleGuideShellAndKeepAllThreeBodies() throws IOException {
        String id = "desert_tortoise";
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        var guide = FaunaStudies.body(id, "base").texture();
        assertEquals(DesertTortoiseRenderer.MALE, guide);
        assertEquals(guide, FaunaStudies.body(id, "field_a").texture());
        for (boolean young : new boolean[]{false, true}) for (boolean male : new boolean[]{false, true}) {
            var original = DesertTortoiseRenderer.textureOf(young, male);
            var painted = MorphTextures.paintedId(original, ink);
            String kind = young ? "young" : male ? "male" : "female";
            assertEquals("textures/coat/desert_tortoise.field_a/desert_tortoise_"+kind+".png", painted.getPath());
            var a = open(original);
            var b = open(painted);
            assertEquals(32, b.getWidth());
            assertEquals(32, b.getHeight());
            int edits = 0;
            for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
                int u = a.getRGB(x,y), v = b.getRGB(x,y);
                assertEquals(u >>> 24, v >>> 24);
                if (u == v) continue;
                boolean rim = young ? y < 4 && x < 12 : y < 6 && x < 18;
                boolean crown = young ? y >= 4 && y < 7 && x < 8 : y >= 6 && y < 11 && x < 14;
                assertTrue(rim || crown, "only the two shell boxes");
                edits++;
            }
            assertEquals(young ? 46 : 96, edits);
            if (young) assertEquals(0xfff5ce7c, b.getRGB(2,4));
            else {
                assertEquals(0xffd8a353, b.getRGB(5,6));
                assertEquals(0xffeab85d, b.getRGB(5,8));
                assertEquals(0xff593727, b.getRGB(4,6));
            }
        }
    }

    @Test void broadBarsStayOnBothOuterLyrebirdFeathers() throws IOException {
        String bird = "superb_lyrebird";
        var host = FaunaStudies.body(bird, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/superb_lyrebird.png", host.toString());
        assertEquals(host, FaunaStudies.body(bird, "field_a").texture());
        var painted = MorphTextures.paintedId(host, WildlifeMorphs.skinPalette(bird, "field_a"));
        assertEquals("textures/coat/superb_lyrebird.field_a/superb_lyrebird.png", painted.getPath());
        var a = open(host);
        var b = open(painted);
        assertEquals(128, b.getWidth());
        assertEquals(64, b.getHeight());
        // Origin and length of each outer feather segment on the unchanged UV net.
        int[][] rails = {{100,15,7},{0,28,7},{16,28,6},{30,28,6},{24,36,4},{34,36,4}};
        int[] edits = new int[rails.length];
        for (int y=0; y<64; y++) for (int x=0; x<128; x++) {
            int u = a.getRGB(x,y), v = b.getRGB(x,y);
            assertEquals(u >>> 24, v >>> 24);
            if (u == v) continue;
            boolean outer = false;
            for (int i=0; i<rails.length; i++) {
                int dx = x-rails[i][0], dy = y-rails[i][1], length = rails[i][2];
                if (dy >= 0 && dy < length && (dx == length || dx == length+1)
                        || dy == length && dx >= 0 && dx < 2*length+1 && dx != length) {
                    edits[i]++;
                    outer = true;
                }
            }
            assertTrue(outer, "only the long faces of the outer feathers can change");
        }
        for (int count : edits) assertTrue(count > 0);
        for (int x : new int[]{22,36}) {
            assertEquals(0xffe9ac6a, b.getRGB(x,29));
            assertEquals(0xffbd7948, b.getRGB(x,30));
        }
        for (int x : new int[]{28,38}) assertEquals(0xff18171e, b.getRGB(x,36));
    }

    @Test void splitStripesUseOnlyTheJungleBody() throws IOException {
        var ink = WildlifeMorphs.skinPalette("tiger", "field_a");
        var body = FaunaStudies.body("tiger", "field_a");
        assertEquals(FaunaStudies.body("tiger", "jungle"), body);
        assertEquals(FaunaStudies.body("tiger", "shiny"), body);
        assertNotEquals(FaunaStudies.body("tiger", "taiga"), body);
        assertEquals("realistic_worldgen:textures/entity/tiger.png", body.texture().toString());
        for (String name : Set.of("tiger.png", "tiger_asleep.png", "tiger_young.png", "tiger_young_asleep.png")) {
            var src = Identifier.parse("realistic_worldgen:textures/entity/" + name);
            var sheet = open(src);
            assertEquals(name.contains("young") ? 64 : 128, sheet.getWidth());
            assertEquals(name.contains("young") ? 32 : 64, sheet.getHeight());
            assertEquals("realistic_worldgen:textures/coat/tiger.field_a/" + name,
                    MorphTextures.paintedId(src, ink).toString());
        }
    }

    @Test void greenWingTipsMatchTheStandingGuideAndOnlyTheCorrectShoulder() throws IOException {
        var preview = new VanillaFaunaPreview();
        var species = "minecraft_parrot";
        var tips = preview.select(species, "real_a");
        assertNotNull(tips);
        assertEquals("Green wing tips", WildlifeMorphs.label(species, "real_a"));
        assertEquals("red_blue", tips.variant());
        assertNotNull(tips.palette());
        var state = new net.minecraft.client.renderer.entity.state.ParrotRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, tips, null));
        assertSame(Parrot.Variant.RED_BLUE, state.variant);
        assertSame(net.minecraft.client.model.animal.parrot.ParrotModel.Pose.STANDING, state.pose);
        var host = ParrotRenderer.getVariantTexture(state.variant);
        assertEquals(java.util.List.of(host.toString()), Files.readAllLines(TABLE).stream()
                .filter(line -> line.startsWith(species + "\t")).map(line -> line.split("\t")[2]).toList());
        for (var variant : Parrot.Variant.values()) {
            var source = ParrotRenderer.getVariantTexture(variant);
            var nativeChoice = preview.select(species, variant.name().toLowerCase(java.util.Locale.ROOT));
            assertNull(nativeChoice.palette());
            assertTrue(VanillaFaunaPreview.populate(state, nativeChoice, null));
            assertSame(variant, state.variant);
            for (byte mask = 0; mask < 16; mask++) {
                boolean redBlue = variant == Parrot.Variant.RED_BLUE;
                assertEquals(redBlue && (mask & 3) == 1 ? tips.palette() : null,
                        MorphTextures.shoulderPalette(mask, true, source));
                assertEquals(redBlue && (mask >> 2) == 1 ? tips.palette() : null,
                        MorphTextures.shoulderPalette(mask, false, source));
            }
        }
        assertNull(MorphTextures.shoulderPalette((byte) 1, true, Identifier.parse("pack:" + host.getPath())));
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
    }

    @Test void noVanillaEntityTexturesAreReplacedByTheMod() throws IOException {
        // Check every paint host plus native forms that must never be used as an underlay.
        var sourcesToCheck = new HashSet<String>();
        for (var variant : Parrot.Variant.values()) sourcesToCheck.add(ParrotRenderer.getVariantTexture(variant).getPath());
        for (String name : Set.of("cow/cow_warm", "wolf/wolf", "cow/cow_cold", "wolf/wolf_snowy",
                "frog/frog_temperate", "frog/frog_warm", "frog/frog_cold", "turtle/turtle", "turtle/turtle_baby",
                "bee/bee_baby", "bee/bee_angry_baby", "bee/bee_nectar_baby", "bee/bee_angry_nectar_baby",
                "nautilus/nautilus_baby", "nautilus/zombie_nautilus", "nautilus/zombie_nautilus_coral",
                "equipment/nautilus_saddle/saddle", "equipment/nautilus_body/copper", "equipment/nautilus_body/iron",
                "equipment/nautilus_body/gold", "equipment/nautilus_body/diamond", "equipment/nautilus_body/netherite")) {
            sourcesToCheck.add("textures/entity/" + name + ".png");
        }
        for (String line : Files.readAllLines(TABLE)) {
            if (line.startsWith("minecraft_")) sourcesToCheck.add(Identifier.parse(line.split("\t")[2]).getPath());
        }
        for (String name : sourcesToCheck) {
            String path = "assets/minecraft/" + name;
            var sources = JournalCoatTests.class.getClassLoader().getResources(path);
            assertEquals(1, java.util.Collections.list(sources).size(), path);
        }
    }

    @Test void beeSpotsKeepTheAngryEyesAndNectarFlecksOnAllFourAdultSheets() throws IOException {
        String species = "minecraft_bee";
        var preview = new VanillaFaunaPreview();
        assertNull(preview.select(species, "base").palette());
        assertNull(preview.select(species, "real_b"));
        var choice = preview.select(species, "real_a");
        assertEquals("Yellow side spots", WildlifeMorphs.label(species, "real_a"));
        assertEquals("base", choice.variant());
        var state = new net.minecraft.client.renderer.entity.state.BeeRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, choice, null));
        assertSame(net.minecraft.world.entity.EntityTypes.BEE, state.entityType);
        assertTrue(state.hasStinger && !state.isBaby && !state.hasNectar && !state.isAngry);

        var names = java.util.List.of("bee", "bee_angry", "bee_nectar", "bee_angry_nectar");
        String prefix = "minecraft:textures/entity/bee/";
        assertEquals(names.stream().map(n -> prefix + n + ".png").collect(java.util.stream.Collectors.toSet()),
                Files.readAllLines(TABLE).stream().filter(s -> s.startsWith(species + "\t"))
                        .map(s -> s.split("\t")[2]).collect(java.util.stream.Collectors.toSet()));
        var nativeSkin = new BufferedImage[4];
        var overlay = new BufferedImage[4];
        for (int i = 0; i < names.size(); i++) {
            var src = Identifier.parse(prefix + names.get(i) + ".png");
            nativeSkin[i] = open(src);
            overlay[i] = open(MorphTextures.paintedId(src, choice.palette()));
        }
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int original = nativeSkin[0].getRGB(x, y);
            for (int i = 0; i < 4; i++) {
                int pixel = nativeSkin[i].getRGB(x, y);
                int marked = CoatPaint.stamp(pixel, pixel, overlay[i].getRGB(x, y));
                if (pixel != original) {
                    assertEquals(pixel, marked, names.get(i));
                    assertNotEquals(marked, CoatPaint.stamp(original, original, overlay[0].getRGB(x, y)));
                }
            }
        }
    }

    @Test void shortBandsStayOnBothFlanksOfTheLivingAdultShell() throws IOException {
        String species = "minecraft_nautilus";
        var preview = new VanillaFaunaPreview();
        assertNull(preview.select(species, "base").palette());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        var choice = preview.select(species, "real_a");
        assertEquals("Short shell bands", WildlifeMorphs.label(species, "real_a"));
        assertEquals("base", choice.variant());
        var state = new net.minecraft.client.renderer.entity.state.NautilusRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, choice, null));
        assertSame(net.minecraft.world.entity.EntityTypes.NAUTILUS, state.entityType);
        assertTrue(state.isInWater && !state.isBaby && state.variant == null);
        assertTrue(state.saddle.isEmpty() && state.bodyArmorItem.isEmpty());

        var source = Identifier.parse("minecraft:textures/entity/nautilus/nautilus.png");
        assertEquals(java.util.List.of(source.toString()), Files.readAllLines(TABLE).stream()
                .filter(line -> line.startsWith(species + "\t")).map(line -> line.split("\t")[2]).toList());
        var id = MorphTextures.paintedId(source, choice.palette());
        assertEquals("realistic_worldgen:textures/coat/minecraft_nautilus.real_a/nautilus.png", id.toString());
        var art = open(id);
        var original = open(source);
        int faces = 0;
        for (int y = 0; y < art.getHeight(); y++) for (int x = 0; x < art.getWidth(); x++) {
            int paint = art.getRGB(x, y);
            if ((paint >>> 24) == 0) continue;
            // NautilusModel shell boxes, upper 14x10x16 and lower 14x8x20.
            int face = y >= 16 && y < 26 ? (x < 16 ? 1 : x >= 30 && x < 46 ? 2 : 0)
                    : y >= 46 && y < 54 ? (x < 20 ? 4 : x >= 34 && x < 54 ? 8 : 0) : 0;
            assertTrue(face != 0, "Outside shell flanks at " + x + "," + y);
            int base = original.getRGB(x, y);
            if (CoatPaint.stamp(base, base, paint) != base) faces |= face;
        }
        assertEquals(15, faces, "Both shell boxes must change visibly on both sides");
    }

    @Test void blackFaceAndLegsSelectsTheBrownTraderBodyAtBothAges() throws IOException {
        var preview = new VanillaFaunaPreview();
        String species = "minecraft_trader_llama";
        var choice = preview.select(species, "real_a");
        assertEquals("Black face and legs", WildlifeMorphs.label(species, "real_a"));
        assertEquals("brown", choice.variant());
        assertEquals(species + ".real_a", choice.palette().design());
        assertNull(preview.select(species, "shiny"));
        var state = new net.minecraft.client.renderer.entity.state.LlamaRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, choice, null));
        assertEquals(net.minecraft.world.entity.EntityTypes.TRADER_LLAMA, state.entityType);
        assertEquals(net.minecraft.world.entity.animal.equine.Llama.Variant.BROWN, state.variant);
        assertTrue(state.isTraderLlama && !state.isBaby && state.bodyItem.isEmpty());
        for (var name : Set.of("llama_brown.png", "llama_brown_baby.png")) {
            var source = Identifier.parse("minecraft:textures/entity/llama/" + name);
            var sheet = open(source);
            assertEquals(name.contains("_baby") ? 64 : 128, sheet.getWidth());
            assertEquals(64, sheet.getHeight());
            assertEquals("realistic_worldgen:textures/coat/minecraft_trader_llama.real_a/" + name,
                    MorphTextures.paintedId(source, choice.palette()).toString());
        }
        for (var nativeForm : Set.of("brown", "white", "creamy", "gray")) {
            assertNull(preview.select(species, nativeForm).palette());
        }
        var domestic = preview.select("minecraft_llama", "brown");
        assertNull(domestic.palette());
        assertTrue(VanillaFaunaPreview.populate(state, domestic, null));
        assertFalse(state.isTraderLlama);
        assertEquals("creamy", preview.select("minecraft_llama", "real_a").variant());
    }

    @Test void lightFlankSpotsAppendOneKnownBrownTraderLook() throws IOException {
        String species = "minecraft_trader_llama";
        assertEquals(java.util.List.of("creamy", "white", "brown", "gray", "real_a", "real_b"),
                WildlifeMorphs.forms().get(species));
        var preview = new VanillaFaunaPreview();
        var spots = preview.select(species, "real_b");
        assertEquals("Light flank spots", WildlifeMorphs.label(species, "real_b"));
        assertEquals("brown", spots.variant());
        assertEquals(species + ".real_b", spots.palette().design());
        var state = new net.minecraft.client.renderer.entity.state.LlamaRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, spots, null));
        assertTrue(state.isTraderLlama && !state.isBaby && state.bodyItem.isEmpty());
        assertEquals(net.minecraft.world.entity.EntityTypes.TRADER_LLAMA, state.entityType);
        assertEquals(net.minecraft.world.entity.animal.equine.Llama.Variant.BROWN, state.variant);
        var domestic = preview.select("minecraft_llama", "real_b");
        assertEquals("creamy", domestic.variant());
        assertEquals("minecraft_llama.real_b", domestic.palette().design());
        assertTrue(VanillaFaunaPreview.populate(state, domestic, null));
        assertFalse(state.isTraderLlama);
        assertEquals(net.minecraft.world.entity.animal.equine.Llama.Variant.CREAMY, state.variant);

        for (boolean baby : new boolean[]{false, true}) {
            var name = baby ? "llama_brown_baby.png" : "llama_brown.png";
            var source = Identifier.parse("minecraft:textures/entity/llama/" + name);
            var layer = MorphTextures.paintedId(source, spots.palette());
            assertEquals("realistic_worldgen:textures/coat/" + species + ".real_b/" + name, layer.toString());
            var mask = open(layer);
            int left = 0, right = 0;
            for (int y = 0; y < mask.getHeight(); y++) for (int x = 0; x < mask.getWidth(); x++) {
                if ((mask.getRGB(x, y) >>> 24) == 0) continue;
                // The adult body is rotated. Only the two side faces are painted on either layout.
                assertTrue(baby ? y >= 28 && y < 34 : y >= 10 && y < 28);
                if (baby ? x < 13 : x >= 29 && x < 39) left++;
                else if (baby ? x >= 21 && x < 34 : x >= 51 && x < 61) right++;
                else fail("Outside fleece at " + x + "," + y);
            }
            assertEquals(baby ? 19 : 51, left);
            assertEquals(baby ? 15 : 42, right);
        }
    }


    @Test void insertingAnAdultRowKeepsEarlierRareSelectionAndPinByKey() {
        String world = "minecraft:overworld";
        for (String species : java.util.List.of("minecraft_camel", "minecraft_dolphin")) {
            var nativeRow = new WildlifePages.Row(species + ".base", true, "", 0, 0);
            var rare = new WildlifePages.Row(species + ".shiny", true, world, 31, -45);
            var field = new WildlifePages.Row(species + ".real_a", false, "", 0, 0);
            var old = WildlifeDiscoveries.update(java.util.List.of(),
                    new WildlifePages(true, java.util.List.of(nativeRow, rare)));
            var index = new FaunaIndex();
            index.refresh(old, world);
            if (index.variant() == 0) index.cycleKnown(1);
            assertEquals(1, index.variant());
            assertEquals("shiny", index.entry().form());
            var expanded = WildlifeDiscoveries.update(old, new WildlifePages(true, java.util.List.of(nativeRow, field, rare)));
            index.refresh(expanded, world);
            assertEquals(2, index.variant());
            assertEquals("shiny", index.entry().form());
            assertEquals(31, index.entry().x());
            assertEquals(-45, index.entry().z());
            assertFalse(index.animal().forms().get(1).seen());
            index.cycleKnown(-1);
            assertEquals("base", index.entry().form());
            index.cycleKnown(1);
            assertEquals("shiny", index.entry().form());
        }
    }

    @Test void adultPointsAndBrowStaySeparateFromNativeAndRareSelections() {
        var preview = new VanillaFaunaPreview();
        for (String name : java.util.List.of("camel", "dolphin")) {
            String species = "minecraft_" + name;
            boolean camel = name.equals("camel");
            var state = camel ? new net.minecraft.client.renderer.entity.state.CamelRenderState()
                    : new net.minecraft.client.renderer.entity.state.DolphinRenderState();
            assertEquals(java.util.List.of("base", "real_a", "shiny"), WildlifeMorphs.forms().get(species));
            assertEquals(camel ? "Dark points" : "Pale brow", WildlifeMorphs.label(species, "real_a"));
            assertEquals(camel ? "White spotting" : "Piebald", WildlifeMorphs.label(species, "shiny"));
            assertNull(preview.select(species, "real_b"));
            for (String key : java.util.List.of("shiny", "real_a", "base", "real_a", "shiny")) {
                var choice = preview.select(species, key);
                assertEquals("base", choice.variant());
                assertTrue(VanillaFaunaPreview.populate(state, choice, null));
                assertFalse(state.isBaby);
                assertEquals(!camel, state.isInWater);
                if (key.equals("base")) assertNull(choice.palette());
                else assertEquals(key.equals("shiny") ? species : species + ".real_a", choice.palette().design());
            }
        }
    }

    @Test void sweptPandaEntersTheKnownRotationOnlyAfterADiscoveryPacket() {
        String species = "minecraft_panda", world = "minecraft:overworld";
        var rows = WildlifeMorphs.forms().get(species).stream()
                .map(key -> new WildlifePages.Row(species + "." + key, key.equals("normal"), "", 0, 0)).toList();
        var start = WildlifeDiscoveries.update(java.util.List.of(), new WildlifePages(true, rows));
        var index = new FaunaIndex();
        index.refresh(start, world);
        index.cycleKnown(1);
        assertEquals("normal", index.entry().form());
        var mark = new WildlifePages.Row(species + ".real_a", true, world, 7, -11);
        index.refresh(WildlifeDiscoveries.update(start, new WildlifePages(false, java.util.List.of(mark))), world);
        assertEquals(2, index.animal().seen());
        index.cycleKnown(1);
        assertEquals("real_a", index.entry().form());
        assertEquals(7, index.entry().x());
        index.cycleKnown(-1);
        assertEquals("normal", index.entry().form());
        assertEquals("", index.entry().dimension());
    }

    @Test void sweptPandaKeepsAllSevenOriginalChoicesAndTheFrontOfTheFace() throws IOException {
        String species = "minecraft_panda";
        var preview = new VanillaFaunaPreview();
        var state = new net.minecraft.client.renderer.entity.state.PandaRenderState();
        for (var gene : net.minecraft.world.entity.animal.panda.Panda.Gene.values()) {
            var original = preview.select(species, gene.getSerializedName());
            assertNull(original.palette());
            assertTrue(VanillaFaunaPreview.populate(state, original, null));
            assertEquals(gene, state.variant);
        }
        assertEquals(8, WildlifeMorphs.forms().get(species).size());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        var swept = preview.select(species, "real_a");
        assertTrue(VanillaFaunaPreview.populate(state, swept, null));
        assertFalse(state.isBaby);
        assertEquals(net.minecraft.world.entity.animal.panda.Panda.Gene.NORMAL, state.variant);
        assertEquals("Swept eye patches", WildlifeMorphs.label(species, "real_a"));
        assertEquals(species + ".real_a", swept.palette().design());
        var source = Identifier.parse("minecraft:textures/entity/panda/panda.png");
        var layer = MorphTextures.paintedId(source, swept.palette());
        assertEquals("realistic_worldgen:textures/coat/minecraft_panda.real_a/panda.png", layer.toString());
        var art = open(layer);
        var original = open(source);
        assertEquals(64, art.getWidth());
        assertEquals(64, art.getHeight());
        int left = 0, right = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int stroke = art.getRGB(x, y), fur = original.getRGB(x, y);
            if ((stroke >>> 24) == 0) continue;
            assertEquals(255, stroke >>> 24);
            assertTrue(y >= 18 && y <= 20 && (x >= 4 && x <= 7 || x >= 23 && x <= 26));
            assertTrue((fur >> 16 & 255) >= 190 && (fur >> 8 & 255) >= 190 && (fur & 255) >= 190);
            assertNotEquals(fur, CoatPaint.stamp(fur, fur, stroke));
            if (x < 8) left++; else right++;
        }
        assertEquals(6, left);
        assertEquals(6, right);

        // Reusing the same guide state must restore both the worried eyelid and the basic panda.
        for (String key : java.util.List.of("worried", "real_a", "normal", "real_a", "worried")) {
            var next = preview.select(species, key);
            assertTrue(VanillaFaunaPreview.populate(state, next, null));
            assertEquals(key.equals("worried") ? net.minecraft.world.entity.animal.panda.Panda.Gene.WORRIED
                    : net.minecraft.world.entity.animal.panda.Panda.Gene.NORMAL, state.variant);
            assertEquals(key.equals("real_a"), next.palette() != null);
        }
    }

    @Test void spottedBlanketUsesTheNativeMuleAndItsOwnFoalSheet() throws IOException {
        var preview = new VanillaFaunaPreview();
        String species = "minecraft_mule";
        var choice = preview.select(species, "real_a");
        assertEquals("Spotted blanket", WildlifeMorphs.label(species, "real_a"));
        assertEquals("base", choice.variant());
        assertEquals("minecraft_mule.real_a", choice.palette().design());
        var state = new net.minecraft.client.renderer.entity.state.DonkeyRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, choice, null));
        assertEquals(net.minecraft.world.entity.EntityTypes.MULE, state.entityType);
        assertFalse(state.isBaby);
        assertFalse(state.hasChest);
        assertNull(preview.select(species, "base").palette());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        for (var name : Set.of("mule.png", "mule_baby.png")) {
            var source = Identifier.parse("minecraft:textures/entity/horse/" + name);
            assertEquals(64, open(source).getWidth());
            assertEquals(64, open(source).getHeight());
            assertEquals("realistic_worldgen:textures/coat/minecraft_mule.real_a/" + name,
                    MorphTextures.paintedId(source, choice.palette()).toString());
        }
    }

    @Test void radiatingShellUsesOnlyTheAdultTurtleBody() throws IOException {
        String species = "minecraft_turtle";
        var preview = new VanillaFaunaPreview();
        assertNull(preview.select(species, "base").palette());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        var choice = preview.select(species, "real_a");
        assertEquals("Radiating shell", WildlifeMorphs.label(species, "real_a"));
        assertEquals("base", choice.variant());
        var state = new net.minecraft.client.renderer.entity.state.TurtleRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, choice, null));
        assertFalse(state.isBaby);
        var adult = Identifier.parse("minecraft:textures/entity/turtle/turtle.png");
        assertEquals(128, open(adult).getWidth());
        assertEquals(64, open(adult).getHeight());
        assertEquals("realistic_worldgen:textures/coat/minecraft_turtle.real_a/turtle.png",
                MorphTextures.paintedId(adult, choice.palette()).toString());
    }

    @Test void maskedCommonFrogUsesTheTemperateBodyWithoutChangingNativePreviews() throws IOException {
        String species = "minecraft_frog";
        var preview = new VanillaFaunaPreview();
        // Warm and cold spawn rules resolve biome tags. Rendering needs no placed biomes.
        var lookup = new net.minecraft.core.RegistrySetBuilder()
                .add(net.minecraft.core.registries.Registries.BIOME, biome -> {})
                .add(net.minecraft.core.registries.Registries.FROG_VARIANT,
                        net.minecraft.world.entity.animal.frog.FrogVariants::bootstrap)
                .build(net.minecraft.core.RegistryAccess.EMPTY);
        var mask = preview.select(species, "real_a");
        assertEquals("Masked common frog", WildlifeMorphs.label(species, "real_a"));
        assertEquals("temperate", mask.variant());
        assertEquals("minecraft_frog.real_a", mask.palette().design());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        var state = new net.minecraft.client.renderer.entity.state.FrogRenderState();
        assertTrue(VanillaFaunaPreview.populate(state, mask, lookup));
        assertEquals("minecraft:textures/entity/frog/frog_temperate.png", state.texture.toString());
        assertEquals("realistic_worldgen:textures/coat/minecraft_frog.real_a/frog_temperate.png",
                MorphTextures.paintedId(state.texture, mask.palette()).toString());
        for (String climate : Set.of("cold", "warm", "temperate")) {
            var nativeChoice = preview.select(species, climate);
            assertNull(nativeChoice.palette());
            assertTrue(VanillaFaunaPreview.populate(state, nativeChoice, lookup));
            assertEquals("minecraft:textures/entity/frog/frog_" + climate + ".png", state.texture.toString());
            assertEquals(48, open(state.texture).getWidth());
            assertEquals(48, open(state.texture).getHeight());
        }
    }

    @Test void dunAndRoanStaySeparateOnBothBrownHorseBodies() throws IOException {
        String species = "minecraft_horse";
        var preview = new VanillaFaunaPreview();
        var horse = new net.minecraft.client.renderer.entity.state.HorseRenderState();
        assertNull(preview.select(species, "shiny"));
        for (var entry : Map.of("real_a", "Bay dun", "real_b", "Bay roan").entrySet()) {
            String form = entry.getKey();
            var choice = preview.select(species, form);
            assertEquals("brown", choice.variant());
            assertEquals(entry.getValue(), WildlifeMorphs.label(species, form));
            assertEquals(species + "." + form, choice.palette().design());
            assertTrue(VanillaFaunaPreview.populate(horse, choice, null));
            assertEquals(net.minecraft.world.entity.animal.equine.Variant.BROWN, horse.variant);
            for (var name : Set.of("horse_brown.png", "horse_brown_baby.png")) {
                var source = Identifier.parse("minecraft:textures/entity/horse/" + name);
                assertEquals(64, open(source).getWidth());
                var body = MorphTextures.paintedId(source, choice.palette());
                assertEquals("realistic_worldgen:textures/coat/" + species + "." + form + "/" + name,
                        body.toString());
                assertEquals(64, open(body).getHeight());
            }
            for (var color : net.minecraft.world.entity.animal.equine.Variant.values()) {
                var original = preview.select(species, color.getSerializedName());
                assertEquals(color.name(), original.enumName());
                assertNull(original.palette());
                assertTrue(VanillaFaunaPreview.populate(horse, original, null));
                assertEquals(color, horse.variant);
            }
        }
        var note = FieldMarks.get(species, "real_b");
        assertEquals("https://vgl.ucdavis.edu/test/roan", note.reference());
        assertFalse(note.lore());
        assertEquals("brown", note.host());
    }

    @Test void nativeNamesAreNotSlotsAndExtraLabelsBelongToTheirHosts() {
        var preview = new VanillaFaunaPreview();
        for (var pair : Map.of("minecraft_wolf", "pale", "minecraft_cow", "warm").entrySet()) {
            var nativeChoice = preview.select(pair.getKey(), pair.getValue());
            assertNotNull(nativeChoice);
            assertEquals(pair.getValue(), nativeChoice.variant());
            assertNull(nativeChoice.palette());
            assertNull(FieldMarks.get(pair.getKey(), pair.getValue()));
            assertNull(WildlifeMorphs.label(pair.getKey(), pair.getValue()));
        }
        assertEquals("woods", preview.select("minecraft_wolf", "real_a").variant());
        assertEquals("temperate", preview.select("minecraft_cow", "real_a").variant());
        assertEquals("Grizzled saddle", WildlifeMorphs.label("minecraft_wolf", "real_a"));
        assertEquals("Dutch Belted", WildlifeMorphs.label("minecraft_cow", "real_a"));
        assertEquals("Hereford", WildlifeMorphs.label("minecraft_cow", "real_b"));
        assertEquals("Piebald", WildlifeMorphs.label("beaver", "shiny"));
        assertEquals("chevron A", WildlifeMorphs.label("manta_ray", "base"));
        assertEquals("calico", FieldMarks.get("crayfish", "shiny").host());
        assertEquals("base,chevron_b", FieldMarks.get("manta_ray", "shiny").host());
    }

    private static Set<String> criteria(String id) throws IOException {
        String path = "/data/realistic_worldgen/advancement/wildlife/" + id + ".json";
        try (var in = JournalCoatTests.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            var file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return file.getAsJsonObject("criteria").keySet();
        }
    }

    @Test void onlyActiveCriteriaHaveJournalPortraits() throws IOException {
        var common = new HashSet<String>();
        var rare = new HashSet<String>();
        WildlifeMorphs.forms().forEach((species, forms) -> {
            for (String form : forms) {
                if (form.equals("shiny")) rare.add(species);
                else common.add(species + "." + form);
            }
        });
        assertEquals(common, criteria("field_guide_v2"));
        assertEquals(rare, criteria("rare_sightings_v2"));
        var archive = criteria("field_guide");
        var oldRare = criteria("rare_sightings");
        for (String key : Set.of("minecraft_wolf.pale", "minecraft_cow.warm")) {
            assertTrue(archive.contains(key), key);
            assertTrue(common.contains(key), key);
        }
        assertTrue(common.contains("minecraft_cow.real_a"));
        assertFalse(archive.contains("minecraft_cow.real_a"));
        assertTrue(archive.contains("minecraft_bee.warm"));
        assertFalse(common.contains("minecraft_bee.warm"));
        assertTrue(oldRare.contains("minecraft_bee"));
        assertFalse(rare.contains("minecraft_bee"));
        var preview = new VanillaFaunaPreview();
        assertNull(preview.select("minecraft_bee", "warm"));
        assertNull(preview.select("minecraft_bee", "shiny"));
    }

    @Test void fynbosFollowsAllFourNativeStateSheets() throws IOException {
        var ink = WildlifeMorphs.skinPalette("dwarf_chameleon", "field_a");
        var states = java.util.List.of("calm", "display", "dark", "pale");
        var state = new DwarfChameleonRenderState();
        for (int flags = 0; flags < 8; flags++) {
            boolean stress = (flags & 4) != 0, sleep = (flags & 2) != 0, display = (flags & 1) != 0;
            var skin = DwarfChameleon.skinFor(stress, display, sleep);
            DwarfChameleonRenderer.fill(state, skin.ordinal(), 0, 0, 0, 0, sleep, stress, 0);
            assertEquals(stress ? 2 : sleep ? 3 : display ? 1 : 0, state.skin);
        }
        assertEquals(DwarfChameleonRenderer.texture(0), FaunaStudies.body("dwarf_chameleon", "field_a").texture());
        for (int i = 0; i < states.size(); i++) {
            var source = DwarfChameleonRenderer.texture(i);
            var id = MorphTextures.paintedId(source, ink);
            assertEquals("textures/coat/dwarf_chameleon.field_a/dwarf_chameleon_" + states.get(i) + ".png",
                    id.getPath());
            var original = open(source);
            var art = open(id);
            int changed = 0;
            for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
                int a = original.getRGB(x,y), b = art.getRGB(x,y);
                assertEquals(a >>> 24, b >>> 24);
                if (a != b && (a >>> 24) != 0) changed++;
            }
            assertEquals(56, changed, states.get(i));
        }
    }

    @Test void brokenStripeFollowsBothAdultDeerBodiesThroughoutTheYear() throws IOException {
        var ink = WildlifeMorphs.skinPalette("red_deer", "field_a");
        assertEquals("red_deer.field_a", ink.design());
        var study = FaunaStudies.body("red_deer", "field_a").texture();
        assertEquals(RedDeerRenderer.skin("stag_summer_hard"), study);
        assertEquals(FaunaStudies.body("red_deer", "base").texture(), study);
        var checked = new HashSet<Identifier>();
        for (var sex : RedDeerRenderState.Sex.values())
            for (var season : RedDeerRenderState.Coat.values())
                for (var rack : org.realisticworldgen.fabric.fauna.AntlerYear.Stage.values()) {
                    var src = RedDeerRenderer.skin(RedDeerRenderer.skinName(false, sex, season, rack));
                    if (!checked.add(src)) continue;
                    var base = open(src);
                    var marked = open(MorphTextures.paintedId(src, ink));
                    int hip = 0, neck = 0, right = 0, left = 0;
                    for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
                        int pixel = marked.getRGB(x, y);
                        if (pixel == base.getRGB(x, y)) continue;
                        assertEquals(base.getRGB(x, y) >>> 24, pixel >>> 24);
                        if (x >= 20 && x <= 26 && y < 8) hip++;
                        else if (x >= 20 && x <= 26 && y >= 13 && y < 20) neck++;
                        else if (x >= 69 && x <= 73 && y >= 6 && y < 15) neck++;
                        else if (y >= 8 && y < 14 && (x == 54 || x == 55 || x == 67 || x == 68)) neck++;
                        else if (y >= 20 && y < 23 && (x < 6 || x >= 14 && x < 19)) right++;
                        else if (y >= 20 && y < 23 && (x >= 28 && x < 33 || x >= 41 && x < 47)) left++;
                        else fail(src + " changed outside the broken stripe at " + x + "," + y);
                    }
                    assertTrue(hip > 24 && neck > 53 && right > 9 && left > 9, src.toString());
                }
        assertEquals(8, checked.size());
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/red_deer.field_a/red_deer_calf.png"));
    }

    @Test void freckledHipposHaveDistinctCalfAndAdultBacksAndKeepNativeFeatures() throws IOException {
        var rare = WildlifeMorphs.skinPalette("hippo", "shiny");
        assertEquals(HippoRenderer.ADULT, FaunaStudies.body("hippo", "shiny").texture());
        assertEquals("hippo", rare.design());
        assertNull(MorphTextures.paintedId(HippoRenderer.ADULT.withPath("textures/entity/hippo.png"), rare));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft",
                HippoRenderer.CALF.getPath()), rare));
        for (boolean calf : new boolean[]{false, true}) {
            var source = HippoRenderer.skin(calf);
            var base = open(source);
            var target = MorphTextures.paintedId(source, rare);
            assertEquals("textures/coat/hippo/" + (calf ? "hippo_young.png" : "hippo.png"), target.getPath());
            var pink = open(target);
            int size = calf ? 64 : 128;
            assertEquals(size, pink.getWidth());
            assertEquals(size, pink.getHeight());
            int changes = 0, freckles = 0;
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                int a = base.getRGB(x, y), b = pink.getRGB(x, y);
                assertEquals(a >>> 24, b >>> 24);
                if (a == b) continue;
                assertEquals(255, a >>> 24);
                changes++;
                if (b == 0xffb49596 || b == 0xff917d85 || b == 0xff796b78 || b == 0xff5e5260) {
                    boolean back = calf ? x >= 12 && x < 20 && y < 12
                            : x >= 40 && x < 62 && y < 40 || x >= 18 && x < 36 && y >= 57 && y < 75;
                    boolean side = calf ? y >= 12 && y < 15 && (x < 12 || x >= 20 && x < 32)
                            : y >= 40 && y < 48 && (x < 40 || x >= 62 && x < 102);
                    assertTrue(back || side, "stray freckle " + x + "," + y);
                    freckles++;
                }
            }
            assertEquals(calf ? 882 : 7000, changes);
            assertEquals(calf ? 20 : 209, freckles);
            // Retain eyes on both sides, nostrils, toes and the adult tusks.
            int[][] landmarks = calf ? new int[][]{{1,21}, {9,21}, {23,21}, {28,21}, {13,32}, {6,40}}
                    : new int[][]{{0,84}, {6,85}, {18,84}, {24,85}, {54,83}, {67,84},
                            {56,97}, {65,97}, {90,108}, {7,124}};
            for (int[] p : landmarks) assertEquals(base.getRGB(p[0], p[1]), pink.getRGB(p[0], p[1]));
        }
    }

    @Test void hippoAndReindeerHaveTheirOwnAdultAndCalfMarks() throws IOException {
        for (String species : java.util.List.of("hippo", "reindeer")) {
            var field = WildlifeMorphs.skinPalette(species, "field_a");
            assertNotNull(field);
            assertEquals(species + ".field_a", field.design());
            assertNull(WildlifeMorphs.skinPalette(species, "base"));
            boolean hippo = species.equals("hippo");
            for (boolean calf : new boolean[]{false, true}) {
                var source = hippo ? HippoRenderer.skin(calf)
                        : calf ? ReindeerRenderer.CALF_TEXTURE : ReindeerRenderer.TEXTURE;
                if (!calf) {
                    assertEquals(source, FaunaStudies.body(species, "base").texture());
                    assertEquals(source, FaunaStudies.body(species, "field_a").texture());
                }
                var path = source.getPath();
                var mask = MorphTextures.paintedId(source, field);
                assertEquals("textures/coat/" + field.design() + "/" + path.substring(path.lastIndexOf('/') + 1),
                        mask.getPath());
                var body = open(source);
                var marked = open(mask);
                assertEquals(body.getWidth(), marked.getWidth());
                assertEquals(body.getHeight(), marked.getHeight());
                int changed = 0;
                for (int y = 0; y < body.getHeight(); y++) for (int x = 0; x < body.getWidth(); x++) {
                    int a = body.getRGB(x,y), b = marked.getRGB(x,y);
                    if (a == b) continue;
                    assertEquals(255, a >>> 24);
                    assertEquals(255, b >>> 24);
                    boolean allowed;
                    if (hippo) {
                        // The two rigs place the four foot panels in different rows.
                        allowed = calf
                                ? y >= 31 && y <= 32 && x >= 10 && x <= 53 || y >= 39 && y <= 40 && x >= 1 && x <= 13
                                : y >= 106 && y <= 108 && x >= 86 && x <= 105 || y >= 122 && y <= 124 && x >= 2 && x <= 87;
                    } else {
                        allowed = calf
                                ? y >= 33 && y <= 36 && x >= 55 && x <= 64
                                : y >= 37 && y <= 42 && x >= 94 && x <= 103;
                    }
                    assertTrue(allowed, "Outside the foot or muzzle panels in " + path + " at " + x + "," + y);
                    changed++;
                }
                assertEquals(hippo ? (calf ? 42 : 131) : (calf ? 19 : 27), changed, path);
            }
        }
    }

    @Test void broadCheekBarsUseOnlyTheGemsbokFaceAndLeaveTheEyesAndNostrils() throws IOException {
        String id = "gemsbok";
        var source = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/gemsbok.png", source.toString());
        assertEquals(source, FaunaStudies.body(id, "field_a").texture());
        var drawing = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "field_a"));
        assertEquals("realistic_worldgen:textures/coat/gemsbok.field_a/gemsbok.png", drawing.toString());
        var base = open(source);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int[] counts = new int[6];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            assertFalse(y == 36 && (x == 25 || x == 34), "eye");
            if (y >= 34 && y < 40 && x >= 20 && x < 40) counts[x < 27 ? 0 : x < 33 ? 1 : 2]++;
            else if (y >= 27 && y < 32 && x >= 71 && x < 75) counts[3]++;
            else if (y >= 32 && y < 36 && x >= 66 && x < 71) counts[4]++;
            else if (y >= 32 && y < 36 && x >= 75 && x < 80) counts[5]++;
            else fail("Outside gemsbok face at "+x+","+y);
        }
        for (int count : counts) assertTrue(count >= 12, "missing face detail");
    }

    @Test void retainedSpotsFitBothAdultLionSheetsAndLeaveTheCubPlain() throws IOException {
        var ink = WildlifeMorphs.skinPalette("lion", "field_a");
        assertEquals("lion.field_a", ink.design());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(LionRenderer.skin(false, true), FaunaStudies.body("lion", form).texture());
        assertNull(MorphTextures.paintedId(LionRenderer.skin(true, false), ink));
        assertNull(MorphTextures.paintedId(LionRenderer.skin(true, true), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/lion/lion.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("realistic_worldgen:textures/entity/other/lion.png"), ink));
        for (boolean male : new boolean[]{false, true}) {
            var host = LionRenderer.skin(false, male);
            var drawing = MorphTextures.paintedId(host, ink);
            String name = male ? "lion_male.png" : "lion.png";
            assertEquals("realistic_worldgen:textures/entity/lion/" + name, host.toString());
            assertEquals("realistic_worldgen:textures/coat/lion.field_a/" + name, drawing.toString());
            var natural = open(host);
            var spotted = open(drawing);
            assertEquals(128, spotted.getWidth());
            assertEquals(64, spotted.getHeight());
            int[] regions = new int[7];
            for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
                int original = natural.getRGB(x,y), applied = spotted.getRGB(x,y);
                if (original == applied) continue;
                assertEquals(255, original >>> 24);
                assertEquals(255, applied >>> 24);
                if (y >= 21 && y < 29 && x >= 74 && x < 116) regions[(x-74)/14]++;
                else if (y >= 35 && y < 43 && x < 14) regions[3]++;
                else if ((y < 6 && x >= 48 && x < 56) || (y < 5 && x >= 77 && x < 87)) regions[4]++;
                else if ((y >= 14 && y < 17 && x < 7) || (y >= 10 && y < 14 && x >= 34 && x < 40)
                        || (y >= 9 && y < 14 && x >= 62 && x < 67)) regions[5]++;
                else if ((y >= 14 && y < 17 && x >= 17 && x < 24) || (y >= 10 && y < 14 && x >= 48 && x < 54)
                        || (y >= 9 && y < 14 && x >= 77 && x < 82)) regions[6]++;
                else fail("Outside lower coat on " + name + " at " + x + "," + y);
            }
            for (int count : regions) assertTrue(count >= 12, name + " missing marking");
        }
    }

    @Test void mountainGoatStripeIsRestrictedToTheAdultRidgeAndTail() throws IOException {
        var ink = WildlifeMorphs.skinPalette("mountain_goat", "field_a");
        var host = MountainGoatRenderer.STANDARD;
        assertEquals("mountain_goat.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/mountain_goat.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("mountain_goat", form).texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/mountain_goat_kid.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/mountain_goat.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/mountain_goat.png"), ink));
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/mountain_goat.field_a/mountain_goat_kid.png"));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/mountain_goat.field_a/mountain_goat.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int[] regions = new int[6];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x >= 61 && x < 67 && y < 7) regions[0]++;
            else if (x >= 80 && x < 86 && y >= 9 && y < 12) regions[1]++;
            else if (x >= 18 && x < 23 && y < 12) regions[2]++;
            else if (x >= 43 && x < 48 && y >= 16 && y < 20) regions[3]++;
            else if (x >= 4 && x < 10 && y >= 42 && y < 46) regions[4]++;
            else if (x < 14 && y >= 46 && y < 48) regions[5]++;
            else fail("Outside the adult ridge and tail at " + x + "," + y);
        }
        for (int region : regions) assertTrue(region >= 8);
        assertEquals(52, regions[4] + regions[5]);
        assertEquals(0xff513929, marked.getRGB(20, 0));
        assertEquals(0xff211e1c, marked.getRGB(7, 42));
    }

    @Test void highStockingsWrapOnlyTheFourStandardManedWolfLegs() throws IOException {
        var ink = WildlifeMorphs.skinPalette("maned_wolf", "field_a");
        var host = ManedWolfRenderer.STANDARD;
        var rare = FaunaStudies.body("maned_wolf", "shiny").texture();
        assertEquals("maned_wolf.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/maned_wolf.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("maned_wolf", form).texture());
        assertEquals("realistic_worldgen:textures/entity/maned_wolf_black.png", rare.toString());
        assertNull(MorphTextures.paintedId(rare, ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/maned_wolf.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/maned_wolf.png"), ink));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/maned_wolf.field_a/maned_wolf.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int[] regions = new int[4];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x < 20 && y >= 28 && y < 35) regions[x / 10]++;
            else if (x >= 98 && x < 126 && y >= 6 && y < 14) regions[2 + (x - 98) / 14]++;
            else fail("Outside the four upper leg wraps at " + x + "," + y);
        }
        assertTrue(regions[0] > 40 && regions[1] > 40 && regions[2] > 70 && regions[3] > 70);
        assertEquals(0xff392f30, marked.getRGB(1, 32));
        assertEquals(0xff493a38, marked.getRGB(98, 9));
    }

    @Test void thornyDevilSaddlesStayOnTheBackAndFlanksOfTheGuideAndWorldHost() throws IOException {
        var ink = WildlifeMorphs.skinPalette("thorny_devil", "field_a");
        var host = ThornyDevilRenderer.STANDARD;
        assertEquals("thorny_devil.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/thorny_devil.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("thorny_devil", form).texture());
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/thorny_devil.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/thorny_devil.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/texas_horned_lizard.png"), ink));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/thorny_devil.field_a/thorny_devil.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(32, marked.getHeight());
        int[] regions = new int[3];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x >= 10 && x < 16 && y < 10) regions[0]++;
            else if (x < 10 && y >= 10 && y < 13) regions[1]++;
            else if (x >= 16 && x < 26 && y >= 10 && y < 13) regions[2]++;
            else fail("Outside thorny devil back or flank at " + x + "," + y);
        }
        assertTrue(regions[0] >= 38 && regions[1] >= 17 && regions[2] >= 17);
        assertEquals(0xffffdf9d, marked.getRGB(13, 5));
        assertEquals(0xff642a1c, marked.getRGB(11, 4));
    }

    @Test void rustySnoutUsesOnlyTheGoldenAdultMarmotSheet() throws IOException {
        var host = MarmotRenderer.skin(false);
        var ink = WildlifeMorphs.skinPalette("marmot", "field_a");
        assertEquals("realistic_worldgen:textures/entity/marmot/marmot.png", host.toString());
        for (String form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("marmot", form).texture());
        assertNull(MorphTextures.paintedId(MarmotRenderer.skin(true), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/marmot.png"), ink));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/marmot.field_a/marmot.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(32, marked.getHeight());
        int snout = 0, head = 0, back = 0;
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x < 6 && y >= 10 && y < 14) {
                assertFalse((x == 2 || x == 3) && y > 10, "nose and lip");
                snout++;
            } else if (x >= 42 && x < 52 && y < 7) {
                assertFalse(y == 4 && (x == 43 || x == 50), "eye");
                head++;
            } else if (x < 42 && y < 10) back++;
            else fail("Outside adult coat at "+x+","+y);
        }
        assertTrue(snout >= 6 && head >= 24 && back >= 36);
    }

    @Test void ibexShoulderPatchesStayOnBothAdultSkins() throws IOException {
        String id = "ibex";
        assertEquals(IbexRenderer.MALE, FaunaStudies.body(id, "base").texture());
        assertEquals(IbexRenderer.MALE, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Dark shoulder patches", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(IbexRenderer.KID, ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(IbexRenderer.MALE.getPath()), ink));
        assertNull(MorphTextures.paintedId(IbexRenderer.MALE.withPath("textures/entity/other/ibex.png"), ink));

        for (var host : java.util.List.of(IbexRenderer.MALE, IbexRenderer.FEMALE)) {
            var drawn = MorphTextures.paintedId(host, ink);
            String file = host.equals(IbexRenderer.MALE) ? "ibex.png" : "ibex_female.png";
            assertEquals("textures/coat/ibex.field_a/" + file, drawn.getPath());
            var original = open(host);
            var marked = open(drawn);
            assertEquals(128, marked.getWidth());
            assertEquals(128, marked.getHeight());
            int changed = 0;
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
                int before = original.getRGB(x, y), after = marked.getRGB(x, y);
                if (before == after) continue;
                assertEquals(255, before >>> 24);
                assertEquals(255, after >>> 24);
                boolean shoulder = y >= 10 && y < 19 && (x < 10 || x >= 20 && x < 30);
                boolean crest = y >= 3 && y < 8 && (x == 10 || x == 11 || x == 18 || x == 19);
                boolean flank = y >= 32 && y < 37 && (x < 7 || x >= 18 && x < 25);
                assertTrue(shoulder || crest || flank, file + " at " + x + "," + y);
                changed++;
            }
            assertEquals(215, changed);
            assertEquals(0xff1f1712, marked.getRGB(2, 17));
            assertEquals(0xff1f1712, marked.getRGB(27, 17));
            assertEquals(0xff2b211a, marked.getRGB(5, 35));
            assertEquals(0xff2b211a, marked.getRGB(19, 35));
        }
    }

    @Test void komodoBarsStayBetweenTheFrontLegs() throws IOException {
        String id = "komodo_dragon";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/komodo_dragon.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Faint chest bars", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/komodo_dragon.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/komodo_dragon.field_a/komodo_dragon.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        int changes = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            assertTrue(x >= 27 && x <= 32 && y >= 11 && y <= 17 && y != 13,
                    "Outside the chest bars at " + x + "," + y);
            changes++;
        }
        assertEquals(20, changes);
    }

    @Test void mallardSaddleOnlyPaintsTheHensUpperBill() throws IOException {
        String id = "duck";
        var drake = FaunaStudies.body(id, "base").texture();
        var hen = FaunaStudies.body(id, "field_a").texture();
        assertEquals(DuckRenderer.DRAKE, drake);
        assertEquals(DuckRenderer.HEN, hen);
        assertEquals("Dark bill saddle", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(drake, ink));
        assertNull(MorphTextures.paintedId(hen.withPath("textures/entity/other/duck_hen.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", hen.getPath()), ink));
        var drawn = MorphTextures.paintedId(hen, ink);
        assertEquals("textures/coat/duck.field_a/duck_hen.png", drawn.getPath());
        var plain = open(hen);
        var marked = open(drawn);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            boolean top = y == 53 && x >= 4 && x <= 6 || y == 54 && x == 6;
            boolean side = y == 56 && (x == 1 || x == 8 || x == 9);
            assertEquals(top || side, a != b, "pixel " + x + "," + y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            assertTrue((b >> 16 & 255) < 100);
        }
        assertTrue((marked.getRGB(5, 54) >> 16 & 255) > 180, "orange gap before the nail");
        assertTrue((marked.getRGB(5, 55) >> 16 & 255) < 100, "dark nail");
    }

    @Test void shoebillSpotsStopAtTheLeftUpperBill() throws IOException {
        String id = "shoebill";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/shoebill.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Linked bill spots", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/shoebill.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/shoebill.field_a/shoebill.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        int top = 0, left = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            if (x >= 83 && x <= 84 && y >= 21 && y <= 26) top++;
            else if ((y == 28 && x >= 86 && x <= 90) || (y == 29 && x == 88)) left++;
            else fail("Outside left upper bill, including the nostril, hook and lower jaw at " + x + "," + y);
        }
        assertEquals(9, top);
        assertEquals(6, left);
    }

    @Test void basiliskCreamStripesStayOnTheTwoUpperFlanks() throws IOException {
        String id = "common_basilisk";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/common_basilisk.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Cream flank stripe", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/common_basilisk.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/common_basilisk.field_a/common_basilisk.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            boolean stripe = y == 7 && (x >= 1 && x <= 5 || x >= 11 && x <= 15);
            boolean bar = y == 8 && (x == 1 || x == 5 || x == 11 || x == 15);
            assertEquals(stripe || bar, a != b, "pixel " + x + "," + y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            if (stripe) assertTrue((b >> 8 & 255) > (a >> 8 & 255));
            if (bar) assertTrue((b >> 8 & 255) < (a >> 8 & 255));
        }
    }

    @Test void mudskipperSpotsFollowBothDorsalFins() throws IOException {
        String id = "mudskipper";
        var host = MudskipperRenderer.TEXTURE;
        assertEquals(host, FaunaStudies.body(id, "base").texture());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Spotted dorsal fins", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(host.getPath()), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/mudskipper.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace("textures/entity/fish/salmon.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace("textures/entity/fish/cod.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/minnow/minnow.png"), ink));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/mudskipper.field_a/mudskipper.png", drawing.getPath());
        var original = open(host);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(32, marked.getHeight());
        var changed = new java.util.BitSet();
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            int before = original.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean cheek = y >= 5 && y < 8 && (x < 5 || x >= 11 && x < 16);
            boolean flank = y >= 3 && y < 6 && (x >= 42 && x < 45 || x >= 49 && x < 52);
            boolean fin = y >= 22 && (x >= 26 && x < 36 && y < 27 || x >= 36 && x < 46 && y < 26);
            assertTrue(cheek || flank || fin, x + "," + y);
            changed.set(y * 64 + x);
        }
        assertEquals(88, changed.cardinality());
        for (int x : new int[]{26, 28, 30, 31, 33, 35}) assertEquals(0xfffff3ce, marked.getRGB(x, 22));
        for (int x : new int[]{27, 33, 36, 40, 41, 45}) assertEquals(0xfff77e30, marked.getRGB(x, 24));
        for (int x : new int[]{36, 39, 42, 45}) assertEquals(0xfff4ad46, marked.getRGB(x, 22));

        var model = new MudskipperModel(MudskipperModel.createBodyLayer().bakeRoot());
        var state = new MudskipperRenderState();
        for (int pose = 0; pose < 3; pose++) {
            state.isInWater = pose == 0;
            state.display = pose == 1 ? .36F : -1;
            state.peck = pose == 2 ? .42F : -1;
            model.setupAnim(state);
            var used = new java.util.BitSet();
            var parts = new HashSet<String>();
            model.root().visit(new com.mojang.blaze3d.vertex.PoseStack(), (stack, path, index, cube) -> {
                for (var face : cube.polygons) {
                    int x0 = 64, y0 = 32, x1 = 0, y1 = 0;
                    for (var v : face.vertices()) {
                        int x = Math.round(v.u() * 64), y = Math.round(v.v() * 32);
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                    for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                        if (!changed.get(y * 64 + x)) continue;
                        parts.add(path);
                        used.set(y * 64 + x);
                    }
                }
            });
            assertEquals(Set.of("/chest/head", "/chest/body", "/chest/dorsal1", "/chest/body/dorsal2"), parts);
            assertEquals(changed, used);
        }
    }

    @Test void oarfishBarsFollowBothFlanksAndLeaveTheFinsAlone() throws IOException {
        String id = "oarfish";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/oarfish.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Slanted bars", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/oarfish.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/oarfish.field_a/oarfish.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        // Two side faces per articulated section. Leave the belly, joints and last segment clear.
        int[][] zones = {{23,18,14,5}, {1,18,14,5}, {63,18,13,5}, {43,18,13,5},
                         {101,17,13,4}, {82,17,13,4}, {94,40,10,3}, {77,40,10,3}};
        int[] covered = new int[zones.length];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            boolean side = false;
            for (int i = 0; i < zones.length; i++) {
                int[] uv = zones[i];
                if (x >= uv[0] && x < uv[0]+uv[2] && y >= uv[1] && y < uv[1]+uv[3]) {
                    covered[i]++;
                    side = true;
                }
            }
            assertTrue(side, "outside flank at " + x + "," + y);
        }
        assertArrayEquals(new int[]{19,18,16,18,14,14,7,7}, covered);
        assertEquals(0xff27314d, marked.getRGB(24, 18));
        assertEquals(0xff788da7, marked.getRGB(27, 22));
    }

    @Test void forkedVeinsOnlyTouchTheTwoAdultElephantEarPlanes() throws IOException {
        String id = "elephant";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals(ElephantRenderer.ADULT, host);
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Forked ear veins", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(ElephantRenderer.CALF, ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/elephant.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/elephant.field_a/elephant.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(256, marked.getWidth());
        assertEquals(192, marked.getHeight());
        int left = 0, right = 0;
        for (int y = 0; y < 192; y++) for (int x = 0; x < 256; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            assertTrue(y >= 22 && y < 37, "outside ear height at " + x + "," + y);
            if (x >= 136 && x < 152) left++;
            else if (x >= 196 && x < 212) right++;
            else fail("outside both ears at " + x + "," + y);
        }
        assertEquals(63, left);
        assertEquals(59, right);
        assertEquals(0xff554d55, marked.getRGB(151, 30));
        assertEquals(0xff4c4551, marked.getRGB(197, 29));
    }

    @Test void broadLeopardSpotsStayOnTheTwoShieldSides() throws IOException {
        String id = "peacock_mantis_shrimp";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/peacock_mantis_shrimp.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Broad leopard spots", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/peacock_mantis_shrimp.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        assertNull(MorphTextures.paintedId(FaunaStudies.body("crab", "base").texture(), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/peacock_mantis_shrimp.field_a/peacock_mantis_shrimp.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(128, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int east = 0, west = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            assertTrue(y >= 8 && y < 12, "outside shield height at " + x + "," + y);
            if (x < 8) west++;
            else if (x >= 13 && x < 21) east++;
            else fail("outside both sides at " + x + "," + y);
        }
        assertEquals(25, east);
        assertEquals(24, west);
        assertEquals(0xff0c1421, marked.getRGB(16, 9));
        assertEquals(0xfff9deb0, marked.getRGB(20, 9));
        assertEquals(0xff0c1421, marked.getRGB(3, 9));
        assertEquals(0xffc6ad86, marked.getRGB(5, 11));
    }

    @Test void whiteTuftWrapsOnlyTheEndOfTheSnowMonkeyTail() throws IOException {
        String id = "snow_monkey";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals(SnowMonkeyRenderer.TEXTURE, host);
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("White tail tuft", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/snow_monkey.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/snow_monkey.field_a/snow_monkey.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int changes = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            boolean horizontal = y >= 23 && y < 25 && x >= 30 && x < 34;
            boolean sides = y >= 26 && y < 28 && (x >= 27 && x < 29 || x >= 33 && x < 37);
            assertTrue(horizontal || sides, "outside the tail tip at " + x + "," + y);
            changes++;
        }
        assertEquals(18, changes);
        assertEquals(0xfffff9ec, marked.getRGB(31, 23));
        assertEquals(0xffa79684, marked.getRGB(33, 24));
        assertEquals(0xfff5efdf, marked.getRGB(27, 26));
        assertEquals(0xfffff9ec, marked.getRGB(35, 26));
        assertEquals(0xffe8e1d2, marked.getRGB(36, 27));
        assertEquals(plain.getRGB(28, 27), marked.getRGB(28, 27));
        assertEquals(plain.getRGB(32, 24), marked.getRGB(32, 24));
    }

    @Test void glassFrogEyespotsStayOnTheAdultDorsum() throws IOException {
        String id = "glass_frog";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/glass_frog.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertTrue(VanillaFaunaPreview.usesRenderer(id));
        assertEquals(10f, FaunaStudyView.openingPitch(id, "base"));
        assertEquals(35f, FaunaStudyView.openingPitch(id, "field_a"));
        assertEquals("Gold eyespots", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace("textures/entity/tadpole/tadpole.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace("textures/block/frogspawn.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(host.getPath()), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/glass_frog.png"), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/glass_frog.field_a/glass_frog.png", drawn.getPath());
        var original = open(host);
        var marked = open(drawn);
        assertEquals(32, marked.getWidth());
        assertEquals(32, marked.getHeight());
        var changed = new java.util.BitSet();
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            int before = original.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean back = y < 6 && x >= 6 && x < 10;
            boolean flank = y >= 6 && y < 8 && (x < 6 || x >= 10 && x < 20);
            boolean crown = y >= 9 && y < 13 && x >= 4 && x < 9;
            boolean temple = y >= 13 && y < 15 && (x < 2 || x >= 11 && x < 13);
            boolean thigh = (y >= 16 && y < 20 && x >= 18 && x < 20)
                    || (y >= 22 && y < 26 && x >= 4 && x < 6);
            assertTrue(back || flank || crown || temple || thigh, x + "," + y);
            changed.set(y * 32 + x);
        }
        assertEquals(60, changed.cardinality());
        assertEquals(0xfffff371, marked.getRGB(7, 1));
        assertEquals(0xff14261d, marked.getRGB(7, 2));
        assertEquals(0xfffff371, marked.getRGB(7, 10));
        assertEquals(0xfff7cc35, marked.getRGB(19, 17));
        assertEquals(0xfffff371, marked.getRGB(4, 24));

        var model = new GlassFrogRenderer.Model(GlassFrogRenderer.Model.layer().bakeRoot());
        var state = new GlassFrogRenderer.State();
        for (int pose = 0; pose < 3; pose++) {
            state.grounded = pose == 0;
            state.spring = pose == 1 ? 1 : 0;
            state.guard = pose == 2 ? 1 : 0;
            model.setupAnim(state);
            var used = new java.util.BitSet();
            model.root().visit(new com.mojang.blaze3d.vertex.PoseStack(), (stack, path, index, cube) -> {
                var part = new java.util.BitSet();
                for (var face : cube.polygons) {
                    int x0 = 32, y0 = 32, x1 = 0, y1 = 0;
                    for (var vertex : face.vertices()) {
                        int x = Math.round(vertex.u() * 32), y = Math.round(vertex.v() * 32);
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                    for (int y = y0; y < y1; y++) part.set(32 * y + x0, 32 * y + x1);
                }
                part.and(changed);
                boolean expected = Set.of("/body", "/body/head", "/body/hind_l", "/body/hind_r").contains(path);
                assertEquals(expected, !part.isEmpty(), path);
                used.or(part);
            });
            assertEquals(changed, used);
        }
    }

    @Test void gorillaNoseprintsStayOnBothAdultMuzzles() throws IOException {
        String id = "gorilla";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/gorilla.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals(14f, FaunaStudyView.openingPitch(id, "base"));
        assertEquals(35f, FaunaStudyView.openingPitch(id, "field_a"));
        assertEquals("Double nose fold", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/gorilla_infant.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/gorilla.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        for (String body : new String[]{"gorilla.png", "gorilla_silverback.png"}) {
            var source = host.withPath("textures/entity/" + body);
            var drawn = MorphTextures.paintedId(source, ink);
            assertEquals("textures/coat/gorilla.field_a/" + body, drawn.getPath());
            var plain = open(source);
            var marked = open(drawn);
            assertEquals(128, marked.getWidth());
            assertEquals(64, marked.getHeight());
            int changes = 0;
            for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
                int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
                if (a == b) continue;
                assertEquals(255, a >>> 24);
                assertEquals(255, b >>> 24);
                assertTrue(y >= 43 && y <= 45 && x >= 27 && x <= 33, body + " outside nose at " + x + "," + y);
                changes++;
            }
            assertEquals(19, changes);
            assertEquals(0xff151721, marked.getRGB(29, 44));
            assertEquals(0xff899499, marked.getRGB(30, 44));
            assertEquals(0xff151721, marked.getRGB(31, 44));
        }
    }

    @Test void canaryStreaksFollowTheAdultWings() throws IOException {
        String id = "canary";
        var host = CanaryRenderer.TEXTURE;
        assertEquals(host, FaunaStudies.body(id, "base").texture());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Olive streaks", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(CanaryRenderer.CHICK_TEXTURE, ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/canary.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/canary.field_a/canary.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        var changed = new java.util.BitSet();
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            changed.set(y * 64 + x);
        }
        assertEquals(667, changed.cardinality());
        for (int x : new int[]{36, 44}) assertEquals(plain.getRGB(x, 8), marked.getRGB(x, 8));
        assertEquals(0xff403935, marked.getRGB(9, 3));
        assertEquals(0xffffe77a, marked.getRGB(8, 27));
        assertEquals(0xffffe77a, marked.getRGB(35, 28));
        assertEquals(0xff2b292b, marked.getRGB(46, 15));

        var model = new CanaryModel(CanaryModel.createBodyLayer().bakeRoot(), false);
        var state = new CanaryRenderState();
        for (float flight : new float[]{0, .5f, 1}) {
            state.fly = flight;
            state.ageInTicks = 6.35f;
            model.setupAnim(state);
            var used = new java.util.BitSet();
            model.root().visit(new com.mojang.blaze3d.vertex.PoseStack(), (stack, path, index, cube) -> {
                var part = new java.util.BitSet();
                for (var face : cube.polygons) {
                    int x0 = 64, y0 = 64, x1 = 0, y1 = 0;
                    for (var vertex : face.vertices()) {
                        int x = Math.round(vertex.u() * 64), y = Math.round(vertex.v() * 64);
                        x0 = Math.min(x0, x);
                        x1 = Math.max(x1, x);
                        y0 = Math.min(y0, y);
                        y1 = Math.max(y1, y);
                    }
                    for (int y = y0; y < y1; y++) part.set(64 * y + x0, 64 * y + x1);
                }
                part.and(changed);
                boolean wing = path.startsWith("/r/body/wing_");
                if (wing) assertFalse(part.isEmpty(), path);
                else if (!Set.of("/r/body", "/r/body/neck0", "/r/body/neck0/head", "/r/body/tail0").contains(path))
                    assertTrue(part.isEmpty(), path);
                used.or(part);
            });
            assertEquals(changed, used);
        }
    }

    @Test void snapperBlotchesAreConfinedToCrownAndTemples() throws IOException {
        String id = "alligator_snapping_turtle";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/alligator_snapping_turtle.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Dark head blotches", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/" + id + ".png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("other", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/" + id + ".field_a/" + id + ".png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        int crown = 0, left = 0, right = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            if (x >= 104 && x <= 110 && y >= 2 && y <= 7) crown++;
            else if ((y == 8 || y == 9) && x >= 98 && x <= (y == 8 ? 100 : 99)) left++;
            else if ((y == 8 || y == 9) && x >= (y == 8 ? 113 : 115) && x <= 116) right++;
            else fail("Unexpected change to eye, jaw or other surface at " + x + "," + y);
        }
        assertEquals(24, crown);
        assertEquals(5, left);
        assertEquals(6, right);
    }

    @Test void twoTusksUseTheirOwnAdultDrawingInTheJournalAndWorld() throws IOException {
        var rare = WildlifeMorphs.skinPalette("narwhal", "shiny");
        var host = NarwhalRenderer.TEXTURE;
        assertEquals(host, FaunaStudies.body("narwhal", "shiny").texture());
        assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(host.getPath()), rare));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/narwhal.png"), rare));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/narwhal_young.png"), rare));
        var sheet = MorphTextures.paintedId(host, rare);
        assertEquals("realistic_worldgen:textures/coat/narwhal/narwhal.png", sheet.toString());
        var base = open(host);
        var shoulder = open(MorphTextures.paintedId(host, WildlifeMorphs.skinPalette("narwhal", "field_a")));
        var twin = open(sheet);
        assertEquals(128, twin.getWidth());
        assertEquals(128, twin.getHeight());
        int distinct = 0;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int original = base.getRGB(x, y), pixel = twin.getRGB(x, y);
            assertEquals(original >>> 24, pixel >>> 24);
            if (pixel == original) continue;
            assertEquals(255, pixel >>> 24);
            if (pixel != shoulder.getRGB(x, y)) distinct++;
        }
        assertTrue(distinct > 40, "visible markings separate from both ordinary looks");
    }

    @Test void narwhalShoulderMarksStayOnTheTwoSidesAndBackOfTheGuideHost() throws IOException {
        var ink = WildlifeMorphs.skinPalette("narwhal", "field_a");
        var host = NarwhalRenderer.TEXTURE;
        assertEquals("narwhal.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/narwhal.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("narwhal", form).texture());
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/narwhal.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/narwhal.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/narwhal_young.png"), ink));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/narwhal.field_a/narwhal.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        int[] regions = new int[3];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (x >= 19 && x < 31 && y >= 6 && y < 18) regions[0]++;
            else if (x >= 2 && x < 17 && y >= 19 && y < 26) regions[1]++;
            else if (x >= 33 && x < 48 && y >= 19 && y < 26) regions[2]++;
            else fail("Outside narwhal shoulder at " + x + "," + y);
        }
        for (int count : regions) assertTrue(count >= 40, "missing shoulder mottles");
        assertEquals(0xffe6eeee, marked.getRGB(26, 14));
        assertTrue((marked.getRGB(26, 14) & 255) > (base.getRGB(26, 14) & 255) + 45);
    }

    @Test void snowyOwlBarsFollowFeatherUvsAndPreserveTheFaceAndWingCuts() throws IOException {
        var source = FaunaStudies.body("snowy_owl", "base").texture();
        assertEquals("realistic_worldgen:textures/entity/snowy_owl.png", source.toString());
        assertEquals(source, FaunaStudies.body("snowy_owl", "field_a").texture());
        var drawing = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette("snowy_owl", "field_a"));
        assertEquals("realistic_worldgen:textures/coat/snowy_owl.field_a/snowy_owl.png", drawing.toString());
        var base = open(source);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        // Body, crown and nape (exclude the face), tail, two arms, two hands.
        int[][] regions = {{0,7,24,6}, {7,0,10,7}, {30,0,7,6}, {24,6,6,5}, {37,6,13,5},
                {44,13,18,6}, {0,13,22,7}, {22,13,22,7}, {0,20,20,5}, {20,20,20,5}};
        int[] changes = new int[regions.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean feather = false;
            for (int i = 0; i < regions.length; i++) {
                var r = regions[i];
                if (x >= r[0] && x < r[0]+r[2] && y >= r[1] && y < r[1]+r[3]) {
                    changes[i]++;
                    feather = true;
                }
            }
            assertTrue(feather, "outside owl plumage at " + x + "," + y);
        }
        for (int changesOnPart : changes) assertTrue(changesOnPart > 0);
        assertEquals(base.getRGB(9,10), marked.getRGB(9,10), "open white throat");
    }

    @Test void stoatPortraitMatchesTheOneBodyAndBothCoatsHaveABlackBrush() throws IOException {
        var base = FaunaStudies.body("stoat", "base").texture();
        assertEquals("realistic_worldgen:textures/entity/stoat.png", base.toString());
        assertEquals(base, FaunaStudies.body("stoat", "field_a").texture());
        var ink = WildlifeMorphs.skinPalette("stoat", "field_a");
        var id = MorphTextures.paintedId(base, ink);
        assertEquals("realistic_worldgen:textures/coat/stoat.field_a/stoat.png", id.toString());
        var white = open(base);
        var brown = open(id);
        assertEquals(64, brown.getWidth());
        assertEquals(32, brown.getHeight());
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++)
            assertEquals(white.getRGB(x, y) >>> 24, brown.getRGB(x, y) >>> 24);
        assertTrue((white.getRGB(13, 5) >> 16 & 255) > 200);
        assertEquals(0xffbf804f, brown.getRGB(13, 5));
        // Distal two texels on top, bottom and opposing sides, then the complete end cap.
        for (var coat : java.util.List.of(white, brown)) {
            for (int[] corner : new int[][]{{38,0}, {40,0}, {30,8}, {46,8}, {48,8}})
                for (int y = corner[1]; y < corner[1] + 2; y++)
                    for (int x = corner[0]; x < corner[0] + 2; x++) {
                        int pixel = coat.getRGB(x, y);
                        assertEquals(255, pixel >>> 24);
                        assertTrue((pixel >> 16 & 255) < 85 && (pixel >> 8 & 255) < 85 && (pixel & 255) < 85);
                    }
        }
    }

    @Test void sweptBandChangesBothSpringbokSidesAndRumpOnly() throws IOException {
        String id = "springbok";
        var source = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/springbok.png", source.toString());
        assertEquals(source, FaunaStudies.body(id, "field_a").texture());
        var drawing = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(id, "field_a"));
        assertEquals("realistic_worldgen:textures/coat/springbok.field_a/springbok.png", drawing.toString());
        var base = open(source);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int[] changed = new int[4];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (y >= 14 && y < 20 && x < 14) changed[0]++;
            else if (y >= 14 && y < 20 && x >= 20 && x < 34) changed[1]++;
            else if (y >= 14 && y < 19 && x >= 34 && x < 40) changed[2]++;
            else if (y < 2 && x >= 14 && x < 20) changed[3]++;
            else fail("Outside springbok flanks and rump at "+x+","+y);
        }
        assertTrue(changed[0] >= 30 && changed[1] >= 30 && changed[2] >= 8 && changed[3] >= 6);
    }

    @Test void gharialBlotchesStayOnTheFourArticulatedTailSides() throws IOException {
        String species = "gharial";
        var source = FaunaStudies.body(species, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/gharial.png", source.toString());
        assertEquals(source, FaunaStudies.body(species, "field_a").texture());
        var drawing = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(species, "field_a"));
        assertEquals("realistic_worldgen:textures/coat/gharial.field_a/gharial.png", drawing.toString());
        var base = open(source);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(64, marked.getHeight());
        int[] counts = new int[4];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (y >= 34 && y <= 36 && x >= 38 && x <= 43) counts[0]++;
            else if (y >= 34 && y <= 36 && x >= 56 && x <= 61) counts[1]++;
            else if (y >= 33 && y <= 34 && x >= 70 && x <= 75) counts[2]++;
            else if (y >= 33 && y <= 34 && x >= 84 && x <= 89) counts[3]++;
            else fail("Outside gharial tail windows at "+x+","+y);
        }
        assertArrayEquals(new int[]{13,17,12,10}, counts);
    }

    @Test void whiteSpotsFollowTheAdultOwlsBackAndFoldedAndOpenWings() throws IOException {
        var body = FaunaStudies.body("burrowing_owl", "base").texture();
        assertEquals(BurrowingOwlRenderer.texture(false), body);
        assertEquals(body, FaunaStudies.body("burrowing_owl", "field_a").texture());
        var ink = WildlifeMorphs.skinPalette("burrowing_owl", "field_a");
        var drawing = MorphTextures.paintedId(body, ink);
        assertEquals("realistic_worldgen:textures/coat/burrowing_owl.field_a/adult.png", drawing.toString());
        assertEquals("White spotting", WildlifeMorphs.label("burrowing_owl", "field_a"));
        var base = open(body);
        var spotted = open(drawing);
        // Upper and lower back, two arm tops and their folded edges, then both outer wings.
        int[][] feathers = {{12,4,4,3}, {27,4,3,2}, {3,24,5,4}, {11,27,5,1},
                {3,29,5,4}, {11,32,5,1}, {19,24,3,3}, {19,29,3,3}};
        boolean[] hasSpot = new boolean[feathers.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int old = base.getRGB(x,y), fresh = spotted.getRGB(x,y);
            if (old == fresh) continue;
            assertEquals(255, old >>> 24);
            assertEquals(255, fresh >>> 24);
            boolean allowed = false;
            for (int i = 0; i < feathers.length; i++) {
                int[] rect = feathers[i];
                if (x >= rect[0] && x < rect[0]+rect[2] && y >= rect[1] && y < rect[1]+rect[3]) {
                    allowed = true;
                    hasSpot[i] |= fresh == 0xfffffdf4 || fresh == 0xffe6e3d5;
                }
            }
            assertTrue(allowed, "outside dorsal feathers at " + x + "," + y);
        }
        for (boolean painted : hasSpot) assertTrue(painted);
    }

    @Test void sunfishPaleClustersStayOnOppositeFlanks() throws IOException {
        String species = "ocean_sunfish";
        var source = FaunaStudies.body(species, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/ocean_sunfish.png", source.toString());
        assertEquals(source, FaunaStudies.body(species, "field_a").texture());
        var drawing = MorphTextures.paintedId(source, WildlifeMorphs.skinPalette(species, "field_a"));
        assertEquals("realistic_worldgen:textures/coat/ocean_sunfish.field_a/ocean_sunfish.png", drawing.toString());
        var base = open(source);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        int left = 0, right = 0;
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x,y), after = marked.getRGB(x,y);
            assertEquals(before >>> 24, after >>> 24);
            if (before == after || (before >>> 24) == 0) continue;
            assertTrue(y >= 18 && y <= 21);
            if (x >= 29 && x <= 36) left++;
            else if (x >= 3 && x <= 10) right++;
            else fail("Mark outside flank at "+x+","+y);
        }
        assertEquals(16, left);
        assertEquals(15, right);
    }

    @Test void pinchedFlankOnlyChangesTheTwoMiddleSideFaces() throws IOException {
        String animal = "spotted_garden_eel";
        var source = FaunaStudies.body(animal,"base").texture();
        assertEquals("realistic_worldgen:textures/entity/spotted_garden_eel.png",source.toString());
        assertEquals(source,FaunaStudies.body(animal,"field_a").texture());
        var drawing = MorphTextures.paintedId(source,WildlifeMorphs.skinPalette(animal,"field_a"));
        assertEquals("realistic_worldgen:textures/coat/spotted_garden_eel.field_a/spotted_garden_eel.png",
                drawing.toString());
        var original = open(source);
        var painted = open(drawing);
        assertEquals(64,painted.getWidth());
        assertEquals(16,painted.getHeight());
        // Middle section at UV 12,0. The head, eyes and gill must stay byte-identical.
        int left=0, right=0;
        for (int y=0; y<16; y++) for (int x=0; x<64; x++) {
            int a=original.getRGB(x,y), b=painted.getRGB(x,y);
            if (a==b) continue;
            assertEquals(a>>>24,b>>>24);
            assertTrue(y>=6 && y<=10);
            if (x>=12 && x<=14) left++;
            else if (x>=18 && x<=20) right++;
            else fail("Outside the two flank marks at "+x+","+y);
        }
        assertEquals(6,left);
        assertEquals(8,right);
        // Each side must retain a single dark bridge between wider lobes.
        for (int u : new int[]{12,18}) {
            int[] widths=new int[5];
            for (int y=0; y<5; y++) for (int x=0; x<3; x++) {
                int rgb=painted.getRGB(u+x,6+y);
                boolean dark=(rgb&255)<128 && (rgb>>8&255)<128 && (rgb>>16&255)<128;
                if (dark) widths[y]++;
                if (x==1 && y<4) assertTrue(dark,"disconnected flank at "+u+","+y);
            }
            assertArrayEquals(new int[]{2,2,1,2,u==12?0:1},widths);
        }
    }

    @Test void unbandedUsesBothYellowSheetsAndTheNormalBookPose() {
        var ink=WildlifeMorphs.skinPalette("seahorse","field_a");
        assertEquals("seahorse.field_a",ink.design());
        assertEquals(SeahorseRenderer.texture(0,false),FaunaStudies.body("seahorse","field_a").texture());
        for (int i=0;i<3;i++) {
            String nativeForm=java.util.List.of("yellow","brown","orange").get(i);
            assertNull(WildlifeMorphs.skinPalette("seahorse",nativeForm));
            assertEquals(SeahorseRenderer.texture(i,false),FaunaStudies.body("seahorse",nativeForm).texture());
        }
        for (boolean bright:new boolean[]{false,true}) {
            var sheet=MorphTextures.paintedId(SeahorseRenderer.texture(0,bright),ink);
            assertEquals("textures/coat/seahorse.field_a/yellow"+(bright?"_bright":"")+".png",sheet.getPath());
        }
    }

    @Test void rhinoCheekFoldsSpareBothEyesAndTheCalf() throws IOException {
        var ink = WildlifeMorphs.skinPalette("white_rhinoceros", "field_a");
        var host = RhinocerosRenderer.skin(false);
        assertEquals("white_rhinoceros.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/white_rhinoceros/white_rhinoceros.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("white_rhinoceros", form).texture());
        assertNull(MorphTextures.paintedId(RhinocerosRenderer.skin(true), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/white_rhinoceros/white_rhinoceros.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/white_rhinoceros.png"), ink));
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/white_rhinoceros.field_a/white_rhinoceros_young.png"));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/white_rhinoceros.field_a/white_rhinoceros.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(128, marked.getWidth());
        assertEquals(128, marked.getHeight());
        int[] regions = new int[2];
        for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            boolean left = x >= 6 && x < 18, right = x >= 32 && x < 44;
            assertTrue(y >= 75 && y < 85 && (left || right));
            assertFalse(y >= 78 && y <= 80 && ((x >= 9 && x <= 12) || (x >= 37 && x <= 40)));
            regions[left ? 0 : 1]++;
        }
        for (int region : regions) assertTrue(region > 32);
        assertEquals(0xff57544e, marked.getRGB(10, 82));
        assertEquals(0xff57544e, marked.getRGB(37, 81));
        assertEquals(0xffcac1ae, marked.getRGB(15, 76));
    }

    @Test void crabMottlesStayOnTheShellAndUpperWalkingLegs() throws IOException {
        var ink = WildlifeMorphs.skinPalette("crab", "field_a");
        var host = CrabRenderer.TEXTURE;
        assertEquals("crab.field_a", ink.design());
        assertEquals("realistic_worldgen:textures/entity/crab.png", host.toString());
        for (var form : java.util.List.of("base", "field_a"))
            assertEquals(host, FaunaStudies.body("crab", form).texture());
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/hermit_crab.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.parse("minecraft:textures/entity/crab.png"), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/crab.png"), ink));
        assertNull(getClass().getResource("/assets/realistic_worldgen/textures/coat/crab.field_a/crab_young.png"));
        var drawing = MorphTextures.paintedId(host, ink);
        assertEquals("realistic_worldgen:textures/coat/crab.field_a/crab.png", drawing.toString());
        var base = open(host);
        var marked = open(drawing);
        assertEquals(64, marked.getWidth());
        assertEquals(32, marked.getHeight());
        int[] regions = new int[5];
        for (int y = 0; y < 32; y++) for (int x = 0; x < 64; x++) {
            int before = base.getRGB(x, y), after = marked.getRGB(x, y);
            if (before == after) continue;
            assertEquals(255, before >>> 24);
            assertEquals(255, after >>> 24);
            if (y < 2 && (x >= 2 && x < 9 || x >= 20 && x < 29 || x >= 42 && x < 49)) regions[0]++;
            else if (y >= 2 && y < 4 && (x >= 18 && x < 20 || x >= 29 && x < 31)) regions[1]++;
            else if (y >= 4 && y < 6 && (x >= 2 && x < 9 || x >= 20 && x < 25)) regions[2]++;
            else if (x >= 2 && x < 6 && y >= 12 && y < 28) regions[y < 20 ? 3 : 4]++;
            else fail("Outside crab markings at " + x + "," + y);
        }
        assertArrayEquals(new int[]{26, 7, 8, 12, 10}, regions);
        assertEquals(0xff25251b, marked.getRGB(28, 0));
        assertEquals(0xffc5ba6f, marked.getRGB(6, 0));
    }

    @Test void tippedWristFeathersStayOnTheFourUpperWingSurfaces() throws IOException {
        String id = "secretarybird";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals("realistic_worldgen:textures/entity/secretarybird.png", host.toString());
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Pale-edged wrist feathers", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/secretarybird.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        var drawn = MorphTextures.paintedId(host, ink);
        assertEquals("textures/coat/secretarybird.field_a/secretarybird.png", drawn.getPath());
        var plain = open(host);
        var marked = open(drawn);
        assertEquals(64, marked.getWidth());
        assertEquals(64, marked.getHeight());
        // Distal arm and proximal hand on either side of each moving wrist.
        int[][] zones = {{38,21,4,7}, {10,33,4,7}, {35,42,4,4}, {12,51,4,4}};
        int[] changes = new int[zones.length];
        for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
            int a = plain.getRGB(x, y), b = marked.getRGB(x, y);
            if (a == b) continue;
            assertEquals(255, a >>> 24);
            assertEquals(255, b >>> 24);
            boolean wrist = false;
            for (int i = 0; i < zones.length; i++) {
                var z = zones[i];
                if (x >= z[0] && x < z[0] + z[2] && y >= z[1] && y < z[1] + z[3]) {
                    changes[i]++;
                    wrist = true;
                }
            }
            assertTrue(wrist, "outside wrist at " + x + "," + y);
        }
        assertArrayEquals(new int[]{23,22,12,9}, changes);
        assertEquals(0xffe4ddbc, marked.getRGB(41, 22));
        assertEquals(0xff1c1a27, marked.getRGB(10, 35));
        assertEquals(0xffe4ddbc, marked.getRGB(37, 43));
        assertEquals(0xff1c1a27, marked.getRGB(15, 53));
    }

    @Test void gliderStripeFitsBothSkinsAndRetainsTheNativeBlink() throws IOException {
        String id = "sugar_glider";
        var host = FaunaStudies.body(id, "base").texture();
        assertEquals(SugarGliderRenderer.TEXTURE, host);
        assertEquals(host, FaunaStudies.body(id, "field_a").texture());
        assertEquals("Black dorsal stripe", WildlifeMorphs.label(id, "field_a"));
        var ink = WildlifeMorphs.skinPalette(id, "field_a");
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/other/sugar_glider.png"), ink));
        assertNull(MorphTextures.paintedId(Identifier.fromNamespaceAndPath("minecraft", host.getPath()), ink));
        assertNull(MorphTextures.paintedId(host.withPath("textures/entity/sugar_glider_kit.png"), ink));
        var awake = open(host);
        var shut = open(SugarGliderRenderer.SHUT);
        var marked = MorphTextures.paintedId(host, ink);
        var asleep = MorphTextures.paintedId(SugarGliderRenderer.SHUT, ink);
        assertEquals("textures/coat/sugar_glider.field_a/sugar_glider.png", marked.getPath());
        assertEquals("textures/coat/sugar_glider.field_a/sugar_glider_sleep.png", asleep.getPath());
        var striped = open(marked);
        var sleeping = open(asleep);
        int paint = 0, lids = 0;
        for (int y = 0; y < 64; y++) for (int x = 0; x < 128; x++) {
            int a = awake.getRGB(x, y), b = striped.getRGB(x, y);
            int c = shut.getRGB(x, y), d = sleeping.getRGB(x, y);
            assertEquals(a >>> 24, b >>> 24);
            assertEquals(c >>> 24, d >>> 24);
            assertEquals(a != c, b != d);
            boolean eye = (x >= 30 && x <= 32 || x >= 36 && x <= 38) && (y == 7 || y == 8);
            if (a != c) {
                assertTrue(eye && y == 7);
                lids++;
            }
            if (eye || y >= 20 || y >= 12 && x >= 76 && x < 106) {
                assertEquals(a, b);
                assertEquals(c, d);
            }
            if (a != b) {
                assertEquals(255, a >>> 24);
                assertEquals(b, d);
                paint++;
            }
        }
        assertEquals(6, lids);
        assertEquals(1003, paint);
        assertEquals(0xff211f29, striped.getRGB(34, 5)); // between the eyes
        assertEquals(0xff211f29, striped.getRGB(10, 3)); // back
        assertEquals(0xff211f29, striped.getRGB(58, 3)); // rump
        assertEquals(0xff211f29, striped.getRGB(14, 19)); // tail tip
        assertEquals(0xff32323f, striped.getRGB(21, 19)); // membrane edge
    }

    private static Map<String, java.util.List<Identifier>> rareMammalSources() {
        return Map.of("walrus", java.util.List.of(WalrusRenderer.TEXTURE, WalrusRenderer.BULL),
                "giraffe", java.util.List.of(GiraffeRenderer.COW, GiraffeRenderer.BULL, GiraffeRenderer.CALF));
    }

    @Test void theFiveNewRareSkinsOnlyAcceptTheCorrespondingOriginalSources() {
        var sources = rareMammalSources();
        for (var pair : sources.entrySet()) {
            String species = pair.getKey();
            var rare = WildlifeMorphs.skinPalette(species, "shiny");
            assertEquals(species, rare.design());
            assertEquals(pair.getValue().getFirst(), FaunaStudies.body(species, "shiny").texture());
            assertEquals(pair.getValue().getFirst(), FaunaStudies.body(species, "base").texture());
            for (var source : pair.getValue()) {
                String filename = source.getPath().substring(source.getPath().lastIndexOf('/') + 1);
                var painted = MorphTextures.paintedId(source, rare);
                assertEquals(Identifier.parse("realistic_worldgen:textures/coat/" + species + "/" + filename), painted);
                assertNull(MorphTextures.paintedId(source.withPath("textures/entity/other/" + filename), rare));
                assertNull(MorphTextures.paintedId(Identifier.withDefaultNamespace(source.getPath()), rare));
                assertNull(MorphTextures.paintedId(painted, rare));
                if (species.equals("giraffe"))
                    assertNull(MorphTextures.paintedId(MorphTextures.paintedId(source,
                            WildlifeMorphs.skinPalette("giraffe", "warm")), rare));
            }
            for (var source : sources.get(species.equals("walrus") ? "giraffe" : "walrus"))
                assertNull(MorphTextures.paintedId(source, rare));
        }
    }

    @Test void releaseSkinsForTwoTuskedWalrusesAndBothSpottedGiraffesRemainIntact() throws Exception {
        // Preexisting resources from r163, including the three independent netted-leg drawings.
        var original = Map.of(
                "entity/walrus.png", "65fd20dd171cd1c4b12759a1fead1b9f36a5eb7d154183ff1a1cdf9f5e8bb0d5",
                "entity/walrus_bull.png", "a6cc20b3d04798afa49933082e10dd47f33e6eb9dbc0d5eab8c12e3757832a81",
                "entity/giraffe/giraffe.png", "3d331193277e0c37f24a126a152a82df375138ac36edc451168b45d0e7b4dbe2",
                "entity/giraffe/giraffe_bull.png", "2498f7a3cd47d5be75b54406be6c00302030b28a269df98213e75a93255b7e2a",
                "entity/giraffe/giraffe_young.png", "1e8dddfaa5f569ff5a9e477c01ca7d183706d35d376428bad54c409ec3f6ec26",
                "coat/giraffe.warm/giraffe.png", "c6f6fcb6d812d3d483ba12d250bd0d2789f1c7616cc6e3044d4f3e6de2442bbf",
                "coat/giraffe.warm/giraffe_bull.png", "c44df735165dc339473f391972a34910393ebf1ff1d47f7026485e35906653fc",
                "coat/giraffe.warm/giraffe_young.png", "6e1a45c2d0e29902b1c6ce350a946ff8dc23b7a83b524fbb2f10caf349bd999c");
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        for (var pair : original.entrySet()) {
            String path = "/assets/realistic_worldgen/textures/" + pair.getKey();
            try (var in = getClass().getResourceAsStream(path)) {
                assertNotNull(in, path);
                assertEquals(pair.getValue(), java.util.HexFormat.of().formatHex(digest.digest(in.readAllBytes())), path);
            }
        }
    }

    @Test void newRareSkinsHaveTheirOwnVisibleInkOnEachNativeBody() throws IOException {
        for (var pair : rareMammalSources().entrySet()) for (var nativeSkin : pair.getValue()) {
            var source = open(nativeSkin);
            var drawing = open(MorphTextures.paintedId(nativeSkin, WildlifeMorphs.skinPalette(pair.getKey(), "shiny")));
            var ordinary = pair.getKey().equals("giraffe")
                    ? open(MorphTextures.paintedId(nativeSkin, WildlifeMorphs.skinPalette("giraffe", "warm"))) : source;
            boolean different = false;
            for (int y = 0; y < source.getHeight(); y++) for (int x = 0; x < source.getWidth(); x++) {
                int rgb = drawing.getRGB(x, y);
                if ((rgb >>> 24) != 255 || (source.getRGB(x, y) >>> 24) != 255) continue;
                if (rgb != source.getRGB(x, y) && rgb != ordinary.getRGB(x, y)) different = true;
            }
            assertTrue(different, nativeSkin::toString);
        }
    }
}
