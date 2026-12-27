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
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.fabric.fauna.FieldMarks;
import org.realisticworldgen.fabric.fauna.RarePattern;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;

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
            assertEquals(width, original.getWidth(), line);
            assertEquals(height, original.getHeight(), line);
            boolean emptySpace = false, hasPaint = false, changed = false;
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
                int pixel = art.getRGB(x,y);
                if ((pixel >>> 24) == 0) emptySpace = true;
                else hasPaint = true;
                int base = original.getRGB(x,y);
                int result = overlay ? CoatPaint.stamp(base, base, pixel) : pixel;
                if ((base >>> 24) != (result >>> 24)) fail("Cutout changed at " + x + "," + y + " in " + id);
                if ((result >>> 24) != 0 && result != base) changed = true;
            }
            assertTrue(hasPaint, line);
            if (overlay) assertTrue(emptySpace, line);
            assertTrue(changed, line);
        }

        var horseSheets = sheets.stream().map(Identifier::getPath)
                .filter(p -> p.startsWith("textures/coat/minecraft_horse.real_a/")).toList();
        assertEquals(Set.of("textures/coat/minecraft_horse.real_a/horse_brown.png",
                "textures/coat/minecraft_horse.real_a/horse_brown_baby.png"), Set.copyOf(horseSheets));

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
                    : form.equals("warm") || form.equals("pale"));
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

    @Test void noVanillaEntityTexturesAreReplacedByTheMod() throws IOException {
        // Check every paint host plus native forms that must never be used as an underlay.
        var sourcesToCheck = new HashSet<String>();
        for (String name : Set.of("cow/cow_warm", "wolf/wolf", "cow/cow_cold", "wolf/wolf_snowy")) {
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

    @Test void bayDunUsesOnlyTheBrownHorseBodyInBothAges() throws IOException {
        String species = "minecraft_horse";
        var preview = new VanillaFaunaPreview();
        var choice = preview.select(species, "real_a");
        assertEquals("brown", choice.variant());
        assertEquals("Bay dun", WildlifeMorphs.label(species, "real_a"));
        assertEquals("minecraft_horse.real_a", choice.palette().design());
        assertNull(preview.select(species, "real_b"));
        assertNull(preview.select(species, "shiny"));
        for (var color : net.minecraft.world.entity.animal.equine.Variant.values()) {
            var nativeChoice = preview.select(species, color.getSerializedName());
            assertEquals(color.name(), nativeChoice.enumName());
            assertNull(nativeChoice.palette());
        }
        var horse = new net.minecraft.client.renderer.entity.state.HorseRenderState();
        assertTrue(VanillaFaunaPreview.populate(horse, choice, null));
        assertEquals(net.minecraft.world.entity.animal.equine.Variant.BROWN, horse.variant);
        for (var name : Set.of("horse_brown.png", "horse_brown_baby.png")) {
            var source = Identifier.parse("minecraft:textures/entity/horse/" + name);
            assertEquals(64, open(source).getWidth());
            assertEquals("realistic_worldgen:textures/coat/minecraft_horse.real_a/" + name,
                    MorphTextures.paintedId(source, choice.palette()).toString());
        }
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
}
