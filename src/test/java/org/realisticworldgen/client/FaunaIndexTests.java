package org.realisticworldgen.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.glyphs.EmptyGlyph;
import org.junit.jupiter.api.Test;
import org.realisticworldgen.client.WildlifeDiscoveries.Entry;
import org.realisticworldgen.fabric.fauna.WildlifePages;
import org.realisticworldgen.fabric.fauna.WildlifeMorphs;
import org.realisticworldgen.fabric.fauna.FieldMarks;
import org.realisticworldgen.fabric.fauna.FaunaNotes;

import static org.junit.jupiter.api.Assertions.*;

class FaunaIndexTests {
    private static final String WORLD = "minecraft:overworld";

    private static JsonObject read(String path) throws IOException {
        try (var stream = FaunaIndexTests.class.getResourceAsStream("/data/realistic_worldgen/"+path+".json")) {
            assertNotNull(stream, path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void sevenArmsStayPrivateUntilTheFifthStarfishFormIsSeen() {
        var id = "starfish";
        var book = new FaunaIndex(java.util.Set.of(id));
        var entries = new ArrayList<Entry>();
        for (var form : WildlifeMorphs.forms().get(id)) entries.add(new Entry(id, form, false, "", 0, 0));
        book.refresh(List.copyOf(entries), WORLD);
        assertEquals("red", book.portrait(book.animal()));
        assertEquals(2, book.formPages());
        entries.set(3, new Entry(id, "ochre_purple", true, WORLD, 11, 4));
        book.refresh(List.copyOf(entries), WORLD);
        book.turnForms(1);
        assertEquals("shiny", book.entry().form());
        assertFalse(book.entry().seen());
        assertNull(WildlifeRecord.forEntry(book.entry()));
        assertEquals("ochre_purple", book.portrait(book.animal()));
        entries.set(4, new Entry(id, "shiny", true, WORLD, 18, 2));
        book.refresh(List.copyOf(entries), WORLD);
        assertEquals(2, book.formsFound());
        assertEquals("shiny", book.portrait(book.animal()));
        var record = WildlifeRecord.forEntry(book.entry());
        assertEquals("pattern", record.kind());
        assertTrue(record.account().contains("Walla Walla University"));
        book.cycleKnown(1);
        assertEquals("ochre_purple", book.entry().form());
        assertNull(WildlifeRecord.forEntry(book.entry()));
        book.cycleKnown(-1);
        assertEquals("shiny", book.entry().form());
    }

    @Test void aBoundSnapperPageDoesNotRevealHeadBlotches() {
        assertHiddenUntilSeen("alligator_snapping_turtle");
    }

    @Test void aBoundBurrowingOwlPageDoesNotRevealWhiteSpotting() {
        assertHiddenUntilSeen("burrowing_owl");
    }

    @Test void aBoundMallardPageKeepsTheBillSaddleHiddenUntilSeen() {
        assertHiddenUntilSeen("duck");
    }

    @Test void aBoundShoebillPageDoesNotRevealTheLinkedSpots() {
        assertHiddenUntilSeen("shoebill");
    }

    @Test void aBoundOilbirdPageKeepsTheSteppedSpotsPrivate() {
        assertHiddenUntilSeen("oilbird");
    }

    @Test void aBoundAardvarkPageKeepsTheWhiteTipPrivate() {
        assertHiddenUntilSeen("aardvark");
    }

    @Test void aBoundPorcupinePageKeepsTheRumpStripePrivate() {
        assertHiddenUntilSeen("crested_porcupine");
    }

    @Test void aBoundSaigaPageHidesTheStripeUntilSeen() {
        assertHiddenUntilSeen("saiga");
    }

    @Test void aBoundIbexPageHidesThePatchesUntilSeen() {
        assertHiddenUntilSeen("ibex");
    }

    @Test void aBoundKomodoPageDoesNotRevealChestBars() {
        assertHiddenUntilSeen("komodo_dragon");
    }

    @Test void aBoundBasiliskPageDoesNotRevealTheFlankStripe() {
        assertHiddenUntilSeen("common_basilisk");
    }

    @Test void aBoundMudskipperPageHidesTheSpotsUntilSeen() {
        assertHiddenUntilSeen("mudskipper");
    }

    @Test void aBoundOarfishPageDoesNotRevealTheBars() {
        assertHiddenUntilSeen("oarfish");
    }

    @Test void aBoundElephantPageDoesNotRevealTheForks() {
        assertHiddenUntilSeen("elephant");
    }

    @Test void aBoundMantisShrimpPageHidesTheNewCarapace() {
        assertHiddenUntilSeen("peacock_mantis_shrimp");
    }

    @Test void aBoundSnowMonkeyPageHidesTheWhiteTuftUntilSeen() {
        assertHiddenUntilSeen("snow_monkey");
    }

    @Test void aBoundGlassFrogPageHidesTheEyespotsUntilSeen() {
        assertHiddenUntilSeen("glass_frog");
    }

    @Test void aBoundGorillaPageHidesTheNoseprintUntilSeen() {
        assertHiddenUntilSeen("gorilla");
    }

    @Test void aBoundCanaryPageHidesTheStreaksUntilSeen() {
        assertHiddenUntilSeen("canary");
    }

    @Test void aBoundVulturePageDoesNotRevealTheBrokenCollar() {
        assertHiddenUntilSeen("bearded_vulture");
    }

    @Test void aBoundRhinoPageOnlyShowsTheFoldOnceSeen() {
        String id = "white_rhinoceros";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundBisonPageOnlyShowsTheCapeOnceSeen() {
        String id = "bison";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundMolePageOnlyShowsTheStreakOnceSeen() {
        String id = "mole";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundSnowshoeHarePageOnlyShowsTheBlazeOnceSeen() {
        String id = "snowshoe_hare";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundKangarooPageOnlyShowsTheBandsOnceSeen() {
        String id = "red_kangaroo";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundAlbatrossPageOnlyShowsTheWedgeOnceSeen() {
        String id = "wandering_albatross";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundBluegillPageDoesNotRevealPaleFinRims() {
        assertHiddenUntilSeen("bluegill");
    }

    @Test void oldManedWolfPageKeepsItsRareSelectionAndSkipsUnknownStockings() {
        assertRareSelectionSurvivesNewMark("maned_wolf");
    }

    @Test void aBoundCatfishPageHidesSpotsAndKeepsASelectedPiebald() {
        assertHiddenUntilSeen("catfish");
        assertRareSelectionSurvivesNewMark("catfish");
    }

    @Test void aBoundSharkPageHidesTheCapAndKeepsASelectedPiebald() {
        assertHiddenUntilSeen("reef_shark");
        assertRareSelectionSurvivesNewMark("reef_shark");
    }

    @Test void aBoundTroutPageHidesMarblingAndKeepsASelectedAurora() {
        assertHiddenUntilSeen("brook_trout");
        assertRareSelectionSurvivesNewMark("brook_trout");
    }

    private static void assertRareSelectionSurvivesNewMark(String id) {
        var index = new FaunaIndex(java.util.Set.of(id));
        var base = new Entry(id, "base", true, WORLD, 1, 2);
        var rare = new Entry(id, "shiny", true, WORLD, 3, 4);
        var hidden = new Entry(id, "field_a", false, "", 0, 0);
        var seen = new Entry(id, "field_a", true, WORLD, 5, 6);
        index.refresh(List.of(base, rare), WORLD);
        index.chooseVariant(1);
        assertEquals(rare, index.entry());
        index.refresh(List.of(base, hidden, rare), WORLD);
        assertEquals(rare, index.entry());
        index.cycleKnown(-1);
        assertEquals(base, index.entry());
        index.cycleKnown(1);
        assertEquals(rare, index.entry());
        index.refresh(List.of(base, seen, rare), WORLD);
        assertEquals(3, index.formsFound());
        index.cycleKnown(-1);
        assertEquals(seen, index.entry());
    }

    @Test void aBoundGoatPageOnlyShowsTheStripeOnceSeen() {
        String id = "mountain_goat";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundPlatypusPageDoesNotRevealTheMottledBill() {
        assertHiddenUntilSeen("platypus");
    }

    private static void assertHiddenUntilSeen(String id) {
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", false, "", 0, 0);
        var hidden = new Entry(id, "field_a", false, "", 0, 0);
        index.refresh(List.of(hidden, standard), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(0, index.formsFound());
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(marked, standard), WORLD);
        assertEquals("field_a", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundRoadrunnerPageDoesNotRevealStreaksUntilSeen() {
        var journal = new FaunaIndex(java.util.Set.of("greater_roadrunner"));
        var original = new Entry("greater_roadrunner", "base", false, "", 0, 0);
        var hidden = new Entry("greater_roadrunner", "field_a", false, "", 0, 0);
        journal.refresh(List.of(hidden, original), WORLD);
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals(0, journal.formsFound());
        var known = new Entry("greater_roadrunner", "field_a", true, WORLD, 8, 12);
        journal.refresh(List.of(known, original), WORLD);
        assertEquals("field_a", journal.portrait(journal.animal()));
        assertEquals(1, journal.formsFound());
    }

    private static List<Entry> publishedForms() throws IOException {
        var records = new ArrayList<Entry>();
        for (var key : read("advancement/wildlife/field_guide_v2").getAsJsonObject("criteria").keySet()) {
            int dot = key.indexOf('.');
            records.add(new Entry(key.substring(0,dot), key.substring(dot+1), true, "", 0, 0));
        }
        for (var key : read("advancement/wildlife/rare_sightings_v2").getAsJsonObject("criteria").keySet()) {
            records.add(new Entry(key, "shiny", true, "", 0, 0));
        }
        return List.copyOf(records);
    }

    @Test void theEntireJournalFitsAndEveryFormIsReachable() throws IOException {
        var records = publishedForms();
        var index = new FaunaIndex();
        index.refresh(records,WORLD);
        assertEquals(WildlifeMorphs.forms().size(),index.size());
        assertEquals(records.size(),index.totalForms());
        var visited = new HashSet<Entry>();
        for (int page = 0; page < index.pages(); page++, index.turn(1)) {
            assertEquals(page,index.page());
            for (int slot = 0; slot < FaunaIndex.PAGE; slot++) {
                int i = page*FaunaIndex.PAGE+slot;
                if (i >= index.size()) break;
                index.select(i);
                for (int j = 0; j < index.animal().forms().size(); j++) {
                    index.chooseVariant(j);
                    assertTrue(visited.add(index.entry()));
                }
            }
        }
        assertEquals(new HashSet<>(records),visited);
        assertEquals(index.size(),index.found());
        assertEquals(records.size(),index.formsFound());
        assertEquals(index.pages()-1,index.page());
    }

    @Test void everyAnimalHasASilhouetteAndAnExistingPortraitSource() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var paths = new HashSet<String>();
        var vanilla = new VanillaFaunaPreview();
        for (var animal : WildlifeMorphs.forms().entrySet()) {
            String species = animal.getKey();
            assertTrue(FaunaSilhouettes.known(species), species);
            // Atlas markers use path-only names. Prevent a future ambiguous pair of pins.
            assertTrue(paths.add(WildlifeMorphs.speciesId(species).getPath()), species);
            for (String form : animal.getValue()) {
                String key = species+"."+form;
                var marks = FieldMarks.get(species,form);
                var ink = WildlifeMorphs.skinPalette(species,form);
                if (species.startsWith("minecraft_")) {
                    var preview = vanilla.select(species,form);
                    assertNotNull(preview,key);
                    assertEquals(WildlifeMorphs.speciesId(species),
                            net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(preview.selector().entityType),key);
                    if (form.equals("real_a") || form.equals("real_b") || form.equals("shiny")) {
                        assertNotNull(marks,key);
                        assertNotNull(ink,key);
                        assertEquals(marks.host(),preview.variant(),key);
                        assertTrue(animal.getValue().contains(preview.variant()),key);
                        assertNull(FieldMarks.get(species,preview.variant()),key);
                        assertEquals(form.equals("shiny") ? species : key,ink.design(),key);
                    } else {
                        assertNull(marks,key);
                        assertNull(ink,key);
                        assertEquals(form,preview.variant(),key);
                    }
                    assertEquals(ink,preview.palette(),key);
                    continue;
                }
                var body = FaunaStudies.body(species, form);
                assertNotNull(body, species+"."+form);
                var texture = body.texture();
                assertTrue(texture.getPath().startsWith("textures/entity/"), texture.toString());
                assertNotNull(getClass().getResource("/assets/"+texture.getNamespace()+"/"+texture.getPath()), texture.toString());
                if (ink != null) {
                    assertNotNull(marks,key);
                    var painted = MorphTextures.paintedId(texture,ink);
                    assertNotNull(painted,key);
                    assertNotNull(getClass().getResource("/assets/"+painted.getNamespace()+"/"+painted.getPath()),painted.toString());
                }
            }
        }
    }

    @Test void rotationKeepsTheWholeSelectedModelOnThePageWithoutRescaling() throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var expected = new HashSet<String>();
        for (var entry : publishedForms()) {
            if (!entry.species().startsWith("minecraft_")) expected.add(entry.species()+"."+entry.form());
        }
        assertFalse(expected.isEmpty());
        var tested = new HashSet<String>();
        // Exercise every gap between the viewer's 24 span samples, plus the original edge angles.
        var angles = new ArrayList<>(List.of(0f,37f,89f,133f,180f,203f,297f,358f,360f,-90f));
        for (int i=0;i<24;i++) angles.add(15*i+7.5f);
        for (var animal : WildlifeMorphs.forms().entrySet()) {
            if (animal.getKey().startsWith("minecraft_")) continue;
            for (var form : animal.getValue()) {
                var model = new FaunaStudyView.Frame(animal.getKey(), form);
                var name = animal.getKey()+"."+form;
                assertTrue(tested.add(name),name);
                float tilt = model.incline.xRot;
                var bounds = new FaunaStudyView.Bounds();
                for (int h : new int[]{72,134}) {
                    model.fit(35,124,h);
                    float zoom = model.zoom;
                    assertTrue(Float.isFinite(zoom) && zoom>0,name);
                    for (float yaw : angles) {
                        model.fit(yaw,124,h);
                        assertEquals(zoom,model.zoom, name);
                        var pose = new com.mojang.blaze3d.vertex.PoseStack();
                        pose.translate(62,h,0);
                        pose.scale(zoom,zoom,-zoom);
                        pose.translate(0f,-1.6010001f,0f);
                        bounds.reset();
                        model.model.setupAnim(net.minecraft.util.Unit.INSTANCE);
                        model.model.root().render(pose,bounds,0,0);
                        assertEquals(tilt,model.incline.xRot,name);
                        assertEquals(model.flat ? 0f : (float)Math.toRadians(-yaw),model.turn.yRot,1e-5f,name);
                        assertTrue(bounds.minX<bounds.maxX && bounds.minY<bounds.maxY,name);
                        assertTrue(bounds.minX>0 && bounds.maxX<124 && bounds.minY>0 && bounds.maxY<h,name);
                        assertEquals(124,bounds.minX+bounds.maxX,.05f,name);
                        assertEquals(h,bounds.minY+bounds.maxY,.05f,name);
                    }
                }
            }
        }
        assertEquals(expected,tested,"every published local study in both viewport sizes");
    }

    @Test void undersideMarkingsFaceTheReaderOnOpeningAndDuringATurn() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        assertAll("Ventral markings",List.of("manta_ray.shiny","whale.warm","painted_turtle.pale")
                .stream().map(key -> () -> checkUnderside(key)));
    }

    private static void checkUnderside(String key) {
        int dot=key.indexOf('.');
        var species=key.substring(0,dot);
        var form=key.substring(dot+1);
        assertTrue(WildlifeMorphs.forms().get(species).contains(form),key);
        var frame=new FaunaStudyView.Frame(species,form);
        for (float yaw : new float[]{0,90,180,270,360}) {
            frame.fit(yaw,124,134);
            float tilt=frame.incline.xRot;
            assertTrue(tilt<0 && tilt>-(float)Math.PI/2,key+" tilt "+Math.toDegrees(tilt));
        }
    }

    @Test void nativePreviewBoundsCoverBothPagesThroughTheFullTurn() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var preview = new VanillaFaunaPreview();
        for (var animal : WildlifeMorphs.forms().entrySet()) {
            if (!animal.getKey().startsWith("minecraft_")) continue;
            for (String form : animal.getValue()) {
                String key=animal.getKey()+"."+form;
                var selected=preview.select(animal.getKey(),form);
                assertNotNull(selected,key);
                var bounds=selected.bounds();
                assertTrue(bounds.width()>0 && bounds.height()>0,key);
                for (int h : new int[]{72,134}) {
                    float zoom=bounds.scale(124,h);
                    assertTrue(Float.isFinite(zoom) && zoom>0 && bounds.width()*zoom<124 && bounds.height()*zoom<h,key);
                }
                for (int yaw=0;yaw<360;yaw+=15) {
                    var off=bounds.offset(yaw);
                    assertTrue(off.isFinite(),key);
                    assertTrue(off.equals(bounds.offset(yaw+360),1e-5f),key);
                    var opposite=bounds.offset(yaw+180);
                    assertEquals(0f,off.x()+opposite.x(),1e-5f,key);
                    assertEquals(2*bounds.centerY(),off.y()+opposite.y(),1e-5f,key);
                }
            }
        }
    }

    @Test void enlargedStudyCyclesOnlyVisibleCoatsAndSkipsHiddenShinies() {
        var index = new FaunaIndex();
        index.cycleKnown(1);
        index.refresh(List.of(new Entry("beaver","base",true,"",0,0),
                new Entry("beaver","pale",false,"",0,0),new Entry("beaver","warm",true,"",0,0),
                new Entry("beaver","shiny",false,"",0,0)),WORLD);
        assertEquals("base",index.entry().form());
        index.cycleKnown(1);
        assertEquals("warm",index.entry().form());
        index.cycleKnown(1);
        assertEquals("base",index.entry().form());
        index.cycleKnown(-1);
        assertEquals("warm",index.entry().form());
        index.refresh(List.of(new Entry("beaver","base",true,"",0,0),
                new Entry("beaver","shiny",false,"",0,0)),WORLD);
        index.cycleKnown(-1);
        assertEquals("base",index.entry().form());
    }

    @Test void golemsAndRescuedHorsesRemainNativeAfterAnExtraCoatPreview() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var preview = new VanillaFaunaPreview();
        var seen = new HashSet<net.minecraft.world.entity.EntityType<?>>();
        for (String path : List.of("iron_golem", "snow_golem", "copper_golem", "skeleton_horse")) {
            String species = "minecraft_" + path;
            assertNotNull(preview.select("minecraft_fox","shiny").palette());
            assertEquals(List.of("base"), WildlifeMorphs.forms().get(species));
            assertTrue(FaunaSilhouettes.known(species));
            var selected = preview.select(species,"base");
            assertNotNull(selected,species);
            assertNull(selected.palette(),species);
            assertTrue(seen.add(selected.selector().entityType),species);
            for (String retired : List.of("warm","pale","shiny")) {
                assertNull(preview.select(species,retired),species+"."+retired);
            }
        }
    }

    private static List<String> fleeceForms() {
        var forms=WildlifeMorphs.forms().get("minecraft_sheep").stream().sorted().toList();
        for (var dye : net.minecraft.world.item.DyeColor.values())
            assertTrue(forms.contains(dye.name().toLowerCase(java.util.Locale.ROOT)),dye.name());
        assertTrue(forms.containsAll(List.of("real_a","real_b")));
        assertFalse(forms.contains("shiny"));
        return forms;
    }

    @Test void longFormListsCanBePagedWithoutTabOrScrolling() {
        var forms=fleeceForms();
        int step=FaunaIndex.FORMS_PER_PAGE;
        int last=(forms.size()-1)/step*step;
        var entries = forms.stream()
                .map(form -> new Entry("minecraft_sheep", form, form.equals(forms.get(last)), "", 0, 0)).toList();
        var index = new FaunaIndex();
        index.refresh(entries, WORLD);
        assertEquals(forms.get(last),index.entry().form());
        assertEquals(4,step);
        assertEquals(Math.ceilDiv(entries.size(),step),index.formPages());
        assertEquals(last,index.firstRow());
        index.turnForms(1);
        assertEquals(last,index.variant());
        for (int first = last-step; first >= 0; first -= step) {
            index.turnForms(-1);
            assertEquals(first, index.variant());
            assertFalse(index.entry().seen());
            assertFalse(FaunaIndex.onMap(index.entry(), WORLD));
        }
        index.turnForms(-1);
        assertEquals(0, index.variant());
        for (int i = 1; i < index.formPages(); i++) index.turnForms(1);
        assertEquals(forms.get(last),index.entry().form());
    }

    @Test void localSightingOpensOnTheLastFormPageAndCyclesAcrossHiddenPages() {
        var moose = new Entry("moose","base",true,"",0,0);
        var entries = new ArrayList<Entry>();
        entries.add(moose);
        for (String form : fleeceForms()) {
            entries.add(switch (form) {
                case "black" -> new Entry("minecraft_sheep",form,true,"",0,0);
                case "pink" -> new Entry("minecraft_sheep",form,true,"minecraft:the_nether",4,7);
                case "white" -> new Entry("minecraft_sheep",form,true,WORLD,9,2);
                default -> new Entry("minecraft_sheep",form,false,"",0,0);
            });
        }
        var index = new FaunaIndex();
        index.refresh(entries,WORLD);
        assertEquals("white",index.entry().form());
        assertEquals((index.formPages()-1)*FaunaIndex.FORMS_PER_PAGE,index.firstRow());
        for (String expected : List.of("black","pink","white")) {
            index.cycleKnown(1);
            assertEquals(expected,index.entry().form());
        }
        for (String expected : List.of("pink","black","white")) {
            index.cycleKnown(-1);
            assertEquals(expected,index.entry().form());
        }

        // A vertical arrow can overshoot a short species row in either direction.
        index.select(index.selected()-FaunaIndex.COLUMNS);
        assertEquals(moose,index.entry());
        index.select(index.selected()+FaunaIndex.COLUMNS);
        assertEquals("white",index.entry().form());
    }

    @Test void missingOffWorldAndLegacyLocationsNeverBecomeMapTargets() {
        var hidden = new Entry("aardvark","base",false,"",0,0);
        var old = new Entry("beaver","base",true,"",0,0);
        var away = new Entry("beaver","shiny",true,"minecraft:the_nether",10,30);
        var local = new Entry("yak","shiny",true,WORLD,0,0);
        var index = new FaunaIndex();
        index.refresh(List.of(hidden,old,away,local),WORLD);
        assertEquals(local,index.entry());
        assertTrue(FaunaIndex.onMap(local,WORLD));
        assertTrue(List.of(hidden,old,away).stream().noneMatch(e -> FaunaIndex.onMap(e,WORLD)));
        assertEquals(2,index.found());
        assertEquals(3,index.formsFound());
        assertEquals(4,index.totalForms());
        assertFalse(index.at(2).discovered());
        index.select(0);
        assertEquals(old,index.entry());
        index.chooseVariant(-1);
        assertEquals(away,index.entry());
        var found = new Entry("aardvark","base",true,WORLD,15,16);
        index.refresh(List.of(found,old,away,local),WORLD);
        assertEquals(away,index.entry());
        index.refresh(List.of(),WORLD);
        assertTrue(index.empty());
    }

    @Test void firstSightingWhileBrowsingOpensTheDiscoveredForm() {
        String end = "minecraft:the_end";
        var base = new WildlifePages.Row("rift_bound.base", false, "", 0, 0);
        var hidden = new WildlifePages.Row("rift_bound.shiny", false, "", 0, 0);
        var rare = new WildlifePages.Row("rift_bound.shiny", true, end, -47, 32);
        var index = new FaunaIndex();
        var initial = WildlifeDiscoveries.update(List.of(), new WildlifePages(true, List.of(base, hidden)));
        index.refresh(initial, end);
        assertFalse(index.animal().discovered());

        var seen = WildlifeDiscoveries.update(initial, new WildlifePages(false, List.of(rare)));
        index.refresh(seen, end);
        assertEquals("shiny", index.entry().form());
        assertTrue(FaunaIndex.onMap(index.entry(), end));
        assertFalse(FaunaIndex.onMap(index.entry(), WORLD));
        assertEquals(1, index.formsFound());
        assertFalse(index.animal().forms().getFirst().seen());

        // A fresh join and an open book should agree. Preserve deliberate selections thereafter.
        var rejoined = new FaunaIndex();
        rejoined.refresh(WildlifeDiscoveries.update(List.of(), new WildlifePages(true, List.of(base, rare))), end);
        assertEquals(rejoined.entry(), index.entry());
        index.chooseVariant(0);
        index.refresh(seen, WORLD);
        assertEquals("base", index.entry().form());
        assertFalse(index.entry().seen());
    }

    @Test void fullRefreshDropsRetiredEntriesAndRejectsStaleDeltas() {
        var retired=new WildlifePages.Row("minecraft_sheep.shiny",true,WORLD,9,12);
        var previous=WildlifeDiscoveries.update(List.of(),new WildlifePages(true,List.of(retired)));
        var current=WildlifeDiscoveries.update(previous,new WildlifePages(true,List.of(
                new WildlifePages.Row("minecraft_sheep.white",false,"",0,0),
                new WildlifePages.Row("minecraft_sheep.real_a",false,"",0,0))));
        assertEquals(2,current.size());
        assertEquals(current,WildlifeDiscoveries.update(current,new WildlifePages(false,List.of(retired))));
        var index=new FaunaIndex();
        index.refresh(previous,WORLD);
        assertTrue(FaunaIndex.onMap(index.entry(),WORLD));
        index.refresh(current,WORLD);
        assertEquals(0,index.formsFound());
        assertFalse(index.animal().discovered());
        assertFalse(FaunaIndex.onMap(index.entry(),WORLD));
        assertTrue(index.animal().forms().stream().noneMatch(e->e.form().equals("shiny")));
    }

    @Test void discoveredNotesWrapInsideThePageAndStayPrivateUntilSeen() throws IOException {
        var font = sixPixelFont();
        int notes = 0;
        for (var e : publishedForms()) {
            var hidden = new Entry(e.species(),e.form(),false,"",0,0);
            var mark = FieldMarks.describe(e.species(),e.form());
            for (boolean closeUp : new boolean[]{false,true}) {
                assertTrue(FaunaMinecraftiaScreen.fieldNoteLines(font,hidden,173,closeUp).isEmpty());
                if (mark == null) {
                    assertTrue(FaunaMinecraftiaScreen.fieldNoteLines(font,e,173,closeUp).isEmpty());
                    continue;
                }
                notes++;
                var evidence = WildlifeRecord.forEntry(e);
                String extra = closeUp && evidence != null ? evidence.account() : LocalMarkings.hint(e);
                // The leftmost rows and caption on a 320-wide GUI, then an interior hover on a wider GUI.
                for (int x : new int[]{173,189,360}) {
                    var lines = FaunaMinecraftiaScreen.fieldNoteLines(font,e,x,closeUp);
                    assertTrue(lines.size() >= 2 && lines.size() <= 18, e::toString);
                    var text = new StringBuilder();
                    for (var line : lines) {
                        assertTrue(font.width(line) <= x-16, e::toString);
                        line.accept((i,style,cp) -> { text.appendCodePoint(cp); return true; });
                    }
                    String expected = (mark.label()+mark.note()+extra).replace(" ","");
                    assertTrue(text.toString().replace(" ","").endsWith(expected),e::toString);
                }
            }
        }
        assertTrue(notes > 0);
    }

    @Test void amberVeinClueBelongsOnlyToTheReadersDiscoveredLore() throws IOException {
        var font = sixPixelFont();
        String id = "geode_mimic";
        String nether = "minecraft:the_nether";
        var hidden = new Entry(id, "pale", false, "", 0, 0);
        var journal = new FaunaIndex(java.util.Set.of(id));
        var copper = new Entry(id, "warm", true, nether, 4, 7);
        var glass = new Entry(id, "shiny", true, nether, 5, 7);
        journal.refresh(List.of(copper, hidden, glass), nether);
        assertTrue(journal.bound(journal.animal()));
        assertTrue(journal.animal().forms().contains(hidden));
        var mark = FieldMarks.describe(id, "pale");
        assertTrue(mark.lore());
        assertEquals("Amber vein", mark.label());
        assertEquals("-", mark.reference());
        var amber = new Entry(id, "pale", true, nether, 6, 7);
        assertNull(WildlifeRecord.forEntry(amber));
        assertEquals("", LocalMarkings.hint(amber));
        assertFalse(FaunaMinecraftiaScreen.localNoteAt(amber, 234, 27));
        for (boolean enlarged : new boolean[]{false, true}) {
            assertTrue(FaunaMinecraftiaScreen.fieldNoteLines(font, hidden, 173, enlarged).isEmpty());
            var text = new StringBuilder();
            for (var line : FaunaMinecraftiaScreen.fieldNoteLines(font, amber, 173, enlarged)) {
                line.accept((i, style, cp) -> { text.appendCodePoint(cp); return true; });
            }
            String shown = text.toString().replace(" ", "");
            assertTrue(shown.contains("Netherquartzore") && shown.contains("lemon-yellowtip"));
        }
        journal.refresh(List.of(copper, amber, glass), nether);
        assertEquals("", LocalMarkings.notes(journal.animal()));
        for (var entry : publishedForms()) {
            var other = FieldMarks.describe(entry.species(), entry.form());
            if (other != null && other.note().contains("lemon-yellow tip"))
                assertEquals("geode_mimic.pale", entry.species() + "." + entry.form());
        }
    }

    @Test void plateauWrenClueNeedsItsOwnDiscovery() {
        var base = new Entry("canyon_wren", "base", true, WORLD, 12, 34);
        var hidden = new Entry("canyon_wren", "warm", false, WORLD, 12, 34);
        var seen = new Entry("canyon_wren", "warm", true, WORLD, 12, 34);
        assertEquals("", LocalMarkings.hint(base));
        assertEquals("", LocalMarkings.hint(hidden));
        assertEquals("With latitude on, look for dark crowns on high cliffs at 18–23° N.", LocalMarkings.hint(seen));
        var journal = new FaunaIndex(java.util.Set.of("canyon_wren"));
        journal.refresh(List.of(base, hidden), WORLD);
        journal.toggleBound();
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base, seen), WORLD);
        assertEquals(LocalMarkings.hint(seen), LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base, hidden), WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
    }

    @Test void blueStripeHintFollowsOnlyMyOwnBlueStripedSnake() {
        var base = new Entry("garter_snake", "base", true, WORLD, 12, 34);
        var checks = new Entry("garter_snake", "pale", true, WORLD, 12, 34);
        var rare = new Entry("garter_snake", "shiny", true, WORLD, 12, 34);
        var hidden = new Entry("garter_snake", "warm", false, WORLD, 12, 34);
        var seen = new Entry("garter_snake", "warm", true, WORLD, 12, 34);
        var journal = new FaunaIndex(java.util.Set.of("garter_snake"));
        journal.refresh(List.of(base, hidden, checks, rare), WORLD);
        journal.toggleBound();
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base, seen, checks, rare), WORLD);
        assertEquals("With latitude on, seek blue stripes by warm coastal ponds at 28–31° N.", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base, hidden, checks, rare), WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
    }

    @Test void cinnamonClueNeedsMyOwnWoodratSighting() {
        var grey = new Entry("cave_woodrat", "buff_grey", true, WORLD, 12, 34);
        var basalt = new Entry("cave_woodrat", "basalt", true, WORLD, 12, 34);
        var hidden = new Entry("cave_woodrat", "cinnamon", false, WORLD, 12, 34);
        var seen = new Entry("cave_woodrat", "cinnamon", true, WORLD, 12, 34);
        assertNull(FieldMarks.get("cave_woodrat", "cinnamon"));
        assertEquals("Neotoma cinerea", FieldMarks.describe("cave_woodrat", "cinnamon").taxon());
        assertEquals("", LocalMarkings.hint(hidden));
        var journal = new FaunaIndex(java.util.Set.of("cave_woodrat"));
        journal.refresh(List.of(grey, basalt, hidden), WORLD);
        journal.toggleBound();
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(grey, basalt, seen), WORLD);
        assertEquals("With latitude on, seek cinnamon backs in volcanic caves at 45–49° N.", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(grey, basalt, hidden), WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
    }

    @Test void grayRumpClueFollowsOnlyMyOwnStandardDoveFlock() {
        var white = new Entry("rock_dove", "warm", true, WORLD, 12, 34);
        var hidden = new Entry("rock_dove", "base", false, WORLD, 12, 34);
        var gray = new Entry("rock_dove", "base", true, WORLD, 12, 34);
        assertNull(FieldMarks.get("rock_dove", "base"));
        assertEquals("Columba livia", FieldMarks.describe("rock_dove", "base").taxon());
        assertEquals("", LocalMarkings.hint(white));
        var journal = new FaunaIndex(java.util.Set.of("rock_dove"));
        journal.refresh(List.of(hidden, white), WORLD);
        journal.toggleBound();
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(gray, white), WORLD);
        assertEquals("With latitude on, look for gray rumps in warm, dry badlands at 16–23° N.", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(hidden, white), WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
    }

    @Test void onlyDocumentedLocalFormsHaveNotesAcrossModelViews() throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var expected = java.util.Set.of("texas_horned_lizard.warm", "texas_horned_lizard.pale",
                "sidewinder.warm", "sidewinder.pale", "african_wild_dog.warm", "african_wild_dog.pale",
                "squirrel.warm", "dwarf_chameleon.field_a", "american_pika.warm", "bighorn_sheep.warm", "bluegill.field_a", "burrowing_owl.field_a",
                "stoat.base", "stoat.field_a", "crab.field_a", "opossum.warm", "opossum.pale", "vicuna.warm", "barn_owl.warm",
                "canyon_wren.warm", "cave_woodrat.cinnamon", "garter_snake.warm", "ostrich.warm", "rock_dove.base",
                "plains_zebra.warm", "starfish.ochre_purple", "musk_ox.warm", "wild_boar.pale", "wildebeest.warm", "spider_monkey.warm");
        var found = new HashSet<String>();
        var journal = new FaunaIndex();
        journal.refresh(publishedForms(), WORLD);
        var font = sixPixelFont();
        for (int i = 0; i < journal.size(); i++) {
            journal.select(i);
            var animal = journal.animal();
            for (var e : animal.forms()) {
                String key = e.species()+"."+e.form();
                assertEquals("", LocalMarkings.hint(new Entry(e.species(),e.form(),false,WORLD,113,74)), key);
                String hint = LocalMarkings.hint(e);
                if (hint.isEmpty()) continue;
                assertTrue(found.add(key), key);
                assertTrue(expected.contains(key), key);
                assertFalse(FieldMarks.describe(e.species(), e.form()).lore(), key);
                assertTrue(LocalMarkings.notes(animal).contains(hint), key);
                assertEquals(hint, LocalMarkings.hint(new Entry(e.species(),e.form(),true,WORLD,113,74)));
                var frame = new FaunaStudyView.Frame(e.species(), e.form());
                for (int height : new int[]{48,72,130,134}) {
                    for (float pitch : new float[]{Float.NaN,-60,55}) {
                        frame.fit(-52,pitch,124,height);
                        FaunaTiltTests.assertFrameFits(frame,124,height);
                    }
                }
            }
            String hints = LocalMarkings.notes(animal);
            if (hints.isEmpty()) continue;
            var layout = new FieldNoteLayout(font);
            String id = animal.species();
            layout.add("Habitat", FaunaNotes.habitat(id));
            layout.add("Favorite treats", FaunaNotes.treats(id));
            layout.add("In the field", FaunaNotes.tip(id));
            int marks = layout.add("Field marks", hints);
            assertTrue(marks >= 0 && marks < layout.count(), id);
            var heading = new StringBuilder();
            for (var line : layout.page(marks)) {
                if (line.title()) line.ink().accept((j,style,cp) -> { heading.appendCodePoint(cp); return true; });
            }
            assertTrue(heading.toString().endsWith("Field marks"), id);
            assertEquals(-1, layout.add("Hidden", ""), id);
            assertTrue(layout.count() <= 3, id);
            var content = new StringBuilder();
            for (int page = 0; page < layout.count(); page++) {
                var lines = layout.page(page);
                assertTrue(lines.size() <= FieldNoteLayout.ROWS, id);
                assertTrue(lines.getFirst().title(), id);
                assertFalse(lines.getLast().title(), id);
                for (var line : lines) {
                    assertTrue(font.width(line.ink()) <= FieldNoteLayout.WIDTH, id);
                    if (!line.title()) line.ink().accept((j,style,cp) -> { content.appendCodePoint(cp); return true; });
                }
            }
            assertTrue(content.toString().replace(" ","").endsWith(hints.replace(" ","")), id);
        }
        assertEquals(expected, found);
    }

    @Test void localNoteTargetFollowsTheSelectedDiscoveryAndClearsTheModelAndLoupe() throws IOException {
        for (var e : publishedForms()) {
            boolean marked = !LocalMarkings.hint(e).isEmpty();
            assertEquals(marked, FaunaMinecraftiaScreen.localNoteAt(e,234,27), e::toString);
            var hidden = new Entry(e.species(),e.form(),false,WORLD,3,8);
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(hidden,234,27), e::toString);
        }
        for (String species : List.of("american_pika","bighorn_sheep","vicuna","barn_owl","plains_zebra","musk_ox","wild_boar",
                "wildebeest","spider_monkey","burrowing_owl")) {
            var journal = new FaunaIndex(java.util.Set.of(species));
            var base = new Entry(species,"base",true,WORLD,3,8);
            String form = switch (species) {
                case "wild_boar" -> "pale";
                case "burrowing_owl" -> "field_a";
                default -> "warm";
            };
            var coat = new Entry(species,form,true,"",0,0);
            var hidden = new Entry(species,form,false,"",0,0);
            journal.refresh(List.of(base,coat),WORLD);
            journal.toggleBound();
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(journal.entry(),234,27));
            journal.cycleKnown(1);
            assertEquals(coat,journal.entry());
            assertTrue(FaunaMinecraftiaScreen.localNoteAt(coat,197,23));
            assertTrue(FaunaMinecraftiaScreen.localNoteAt(coat,270.5,31.5));
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(coat,181,27)); // count
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(coat,234,22)); // title
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(coat,234,32)); // model
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(coat,273,27)); // loupe
            journal.refresh(List.of(base,hidden),WORLD);
            assertEquals(hidden,journal.entry());
            assertFalse(FaunaMinecraftiaScreen.localNoteAt(journal.entry(),234,27));
        }
    }

    @Test void shoreAndWoodlandHintsBelongOnlyToTheReadersExactSightings() {
        var journal = new FaunaIndex(java.util.Set.of("crab", "opossum"));
        var shell = new Entry("crab", "field_a", true, "", 0, 0);
        var feet = new Entry("opossum", "warm", true, WORLD, 5, 7);
        var cheeks = new Entry("opossum", "pale", true, "", 0, 0);
        var cinnamon = new Entry("opossum", "shiny", true, WORLD, 5, 7);
        var hiddenFeet = new Entry("opossum", "warm", false, "", 0, 0);
        var hiddenCheeks = new Entry("opossum", "pale", false, "", 0, 0);
        var rock = LocalMarkings.hint(shell);
        var cool = LocalMarkings.hint(feet);
        var warm = LocalMarkings.hint(cheeks);
        assertTrue(rock.contains("bare rock") && rock.contains("open water"));
        assertTrue(cool.contains("birch") && cool.contains("white forefeet"));
        assertTrue(warm.contains("swamps") && warm.contains("white cheeks"));
        assertFalse(FaunaIndex.onMap(shell, WORLD));
        assertEquals("", LocalMarkings.hint(new Entry("crab", "retired", true, WORLD, 1, 2)));
        journal.refresh(List.of(new Entry("crab", "base", true, WORLD, 1, 2),
                new Entry("crab", "field_a", false, "", 0, 0)), WORLD);
        journal.toggleBound();
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(shell), WORLD);
        assertEquals(rock, LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(cinnamon, hiddenFeet, hiddenCheeks), WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(cinnamon, feet, hiddenCheeks), WORLD);
        assertEquals(cool, LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(cinnamon, feet, cheeks), WORLD);
        assertEquals(warm + " " + cool, LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(cinnamon, hiddenFeet, cheeks), WORLD);
        assertEquals(warm, LocalMarkings.notes(journal.animal()));
    }

    @Test void sharingAPageNeverSharesItsReadersLocalMarkings() {
        var journal = new FaunaIndex(java.util.Set.of("sidewinder"));
        var base = new Entry("sidewinder","base",true,WORLD,5,17);
        var pink = new Entry("sidewinder","warm",true,"",0,0);
        var gray = new Entry("sidewinder","pale",true,WORLD,1,2);
        var hidden = List.of(base,pink,gray).stream()
                .map(e -> new Entry(e.species(),e.form(),false,"",0,0)).toList();
        journal.refresh(hidden,WORLD);
        journal.toggleBound();
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base,hidden.get(1),hidden.get(2)),WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
        journal.refresh(List.of(base,pink,hidden.get(2)),WORLD);
        var previous = journal.animal();
        assertEquals(LocalMarkings.hint(pink), LocalMarkings.notes(previous));
        assertTrue(LocalMarkings.notes(previous).contains("red sand"));
        assertFalse(FaunaIndex.onMap(pink,WORLD));
        journal.refresh(List.of(base,pink,gray),WORLD);
        assertNotSame(previous,journal.animal());
        assertTrue(LocalMarkings.notes(journal.animal()).contains("gravel"));
        journal.refresh(hidden,WORLD);
        assertEquals("", LocalMarkings.notes(journal.animal()));
        assertEquals(0,journal.formsFound());
    }

    @Test void bookAndFeatherUnlockTheCatalogue() throws IOException {
        String id = "realistic_worldgen:fauna_minecraftia";
        var recipe = read("recipe/fauna_minecraftia");
        assertEquals(id,recipe.getAsJsonObject("result").get("id").getAsString());
        assertEquals(List.of("minecraft:book","minecraft:feather"),recipe.getAsJsonArray("ingredients")
                .asList().stream().map(value -> value.getAsString()).sorted().toList());
        var unlock = read("advancement/recipes/tools/fauna_minecraftia");
        assertEquals(id,unlock.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString());
    }

    private static Font sixPixelFont() {
        class TestGlyphs implements Font.Provider, GlyphSource {
            private final BakedGlyph glyph = new EmptyGlyph(6).bake(null);
            public GlyphSource glyphs(net.minecraft.network.chat.FontDescription face) { return this; }
            public BakedGlyph getGlyph(int code) { return glyph; }
            public BakedGlyph getRandomGlyph(net.minecraft.util.RandomSource r, int code) { throw new AssertionError(); }
            public EffectGlyph effect() { throw new AssertionError(); }
        }
        return new Font(new TestGlyphs());
    }

    @Test void boundSnowyOwlEntryCannotRevealBarredPlumage() {
        var journal = new FaunaIndex(java.util.Set.of("snowy_owl"));
        var original = new Entry("snowy_owl", "base", false, "", 0, 0);
        var hidden = new Entry("snowy_owl", "field_a", false, "", 0, 0);
        journal.refresh(List.of(hidden, original), WORLD);
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals(0, journal.formsFound());
        var sighted = new Entry("snowy_owl", "field_a", true, WORLD, 14, 7);
        journal.refresh(List.of(sighted, original), WORLD);
        assertEquals("field_a", journal.portrait(journal.animal()));
        assertEquals(1, journal.formsFound());
    }

    @Test void theBoundPupfishPageHidesUnseenBarsEvenAfterAnEarlierDiscovery() {
        var journal = new FaunaIndex(java.util.Set.of("pupfish"));
        var base = new Entry("pupfish", "base", true, WORLD, 14, 4);
        var unseen = new Entry("pupfish", "field_a", false, "", 0, 0);
        var bars = new Entry("pupfish", "field_a", true, WORLD, 33, 5);
        journal.refresh(List.of(base, unseen), WORLD);
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals(1, journal.formsFound());
        journal.refresh(List.of(bars), WORLD);
        assertEquals("field_a", journal.portrait(journal.animal()));
        journal.refresh(List.of(base, unseen), WORLD);
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals(1, journal.formsFound());
    }

    @Test void aBoundPtarmiganPageCannotShowDarkMottlingBeforeASighting() {
        var journal = new FaunaIndex(java.util.Set.of("ptarmigan"));
        var original = new Entry("ptarmigan", "base", false, "", 0, 0);
        var hidden = new Entry("ptarmigan", "field_a", false, "", 0, 0);
        journal.refresh(List.of(hidden, original), WORLD);
        assertEquals("base", journal.portrait(journal.animal()));
        assertEquals(0, journal.formsFound());
        var known = new Entry("ptarmigan", "field_a", true, WORLD, 8, 12);
        journal.refresh(List.of(known, original), WORLD);
        assertEquals("field_a", journal.portrait(journal.animal()));
        assertEquals(1, journal.formsFound());
    }

    @Test void theBookNeverGivesSightingCreditForAFieldPage() {
        var journal=new FaunaIndex(java.util.Set.of("sable","stoat"));
        var seen=new Entry("barn_owl","base",true,WORLD,7,9);
        var hidden=new Entry("sable","base",false,"",0,0);
        var added=new Entry("stoat","base",false,"",0,0);
        var unknown=new Entry("red_panda","base",false,"",0,0);
        journal.refresh(List.of(seen,hidden,added,unknown),WORLD);
        assertTrue(journal.selectSpecies("sable"));
        assertTrue(journal.readable(journal.animal()));
        assertFalse(journal.animal().discovered());
        assertFalse(FaunaIndex.onMap(journal.entry(),WORLD));
        journal.toggleBound();
        assertEquals(2,journal.size());
        assertEquals(4,journal.totalAnimals());
        assertEquals(1,journal.found());
        assertEquals(1,journal.formsFound());
        assertEquals(hidden,journal.entry());
        assertFalse(journal.selectSpecies("red_panda"));
        var sighted=new Entry("sable","base",true,WORLD,11,-22);
        journal.refresh(List.of(seen,sighted,added,unknown),WORLD);
        assertEquals(sighted,journal.entry());
        assertEquals(2,journal.found());
        assertTrue(FaunaIndex.onMap(journal.entry(),WORLD));
        journal.toggleBound();
        assertEquals(4,journal.size());
        assertTrue(journal.selectSpecies("red_panda"));
        assertFalse(journal.readable(journal.animal()));
    }

    @Test void portraitsRespectBindingsAndPersonalDiscoveries() {
        var forms = WildlifeMorphs.forms();
        var journal = new FaunaIndex(java.util.Set.of("sable","minecraft_wolf"));
        var rows = new ArrayList<Entry>();
        for (var name : List.of("sable","minecraft_wolf","beaver","red_panda"))
            for (var form : forms.get(name)) rows.add(new Entry(name,form,
                    name.equals("beaver") && (form.equals("base") || form.equals("shiny")), "",0,0));
        journal.refresh(rows,WORLD);
        for (var name : List.of("sable","minecraft_wolf")) {
            assertTrue(journal.selectSpecies(name));
            assertEquals(forms.get(name).getFirst(),journal.portrait(journal.animal()));
            assertFalse(journal.entry().seen());
        }
        assertTrue(journal.selectSpecies("red_panda"));
        assertNull(journal.portrait(journal.animal()));
        assertTrue(journal.selectSpecies("beaver"));
        assertEquals("base",journal.portrait(journal.animal()));
        journal.cycleKnown(1);
        assertEquals("shiny",journal.portrait(journal.animal()));
        assertEquals(1,journal.found());
        assertEquals(2,journal.formsFound());
    }

    @Test void thumbnailsFitAtInventorySize() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var animal : WildlifeMorphs.forms().entrySet()) {
            if (VanillaFaunaPreview.usesRenderer(animal.getKey())) continue;
            for (String form : animal.getValue()) {
                var frame = new FaunaStudyView.Frame(animal.getKey(),form);
                frame.portrait(-54,19,19);
                FaunaTiltTests.assertFrameFits(frame,19,19);
            }
        }
    }

    @Test void fullCatalogueNotesFitWithTheirHeadings() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var font=sixPixelFont();
        for(String id:WildlifeMorphs.forms().keySet()) {
            var pages=new FieldNoteLayout(font);
            pages.add("Habitat",FaunaNotes.habitat(id));
            pages.add("Favorite treats",FaunaNotes.treats(id));
            pages.add("In the field",FaunaNotes.tip(id));
            assertTrue(pages.count()>0&&pages.count()<=2,id);
            for(int i=0;i<pages.count();i++) {
                var lines=pages.page(i);
                assertTrue(lines.size()<=FieldNoteLayout.ROWS,id);
                assertTrue(lines.getFirst().title(),id);
                assertFalse(lines.getLast().title(),id);
                for(var line:lines)assertTrue(font.width(line.ink())<=FieldNoteLayout.WIDTH,id);
            }
        }
    }

    @Test void aBoundCrabPageOnlyShowsTheMottleOnceSeen() {
        String id = "crab";
        assertHiddenUntilSeen(id);
        var index = new FaunaIndex(java.util.Set.of(id));
        var standard = new Entry(id, "base", true, WORLD, 10, 4);
        var unseen = new Entry(id, "field_a", false, "", 0, 0);
        var marked = new Entry(id, "field_a", true, WORLD, 14, 7);
        index.refresh(List.of(standard, unseen), WORLD);
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.refresh(List.of(standard, marked), WORLD);
        index.cycleKnown(1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("base", index.portrait(index.animal()));
        index.cycleKnown(-1);
        assertEquals("field_a", index.portrait(index.animal()));
        index.refresh(List.of(standard, unseen), WORLD);
        assertEquals("base", index.portrait(index.animal()));
        assertEquals(1, index.formsFound());
    }

    @Test void aBoundSecretarybirdPageDoesNotRevealTheWristMark() {
        assertHiddenUntilSeen("secretarybird");
    }

    @Test void aBoundGliderPageHidesTheStripeUntilSeen() {
        assertHiddenUntilSeen("sugar_glider");
    }

    @Test void aBoundPageDoesNotRevealPairedTusksOrAnUnspottedCoat() {
        for (String id : List.of("walrus", "giraffe")) {
            var book = new FaunaIndex(java.util.Set.of(id));
            var entries = new ArrayList<Entry>();
            for (var form : WildlifeMorphs.forms().get(id)) entries.add(new Entry(id, form, false, "", 0, 0));
            book.refresh(List.copyOf(entries), WORLD);
            assertEquals("base", book.portrait(book.animal()));
            assertEquals(0, book.formsFound());
            entries.set(entries.size() - 1, new Entry(id, "shiny", true, WORLD, 6, 8));
            book.refresh(List.copyOf(entries), WORLD);
            assertEquals(1, book.formsFound());
            assertEquals("shiny", book.portrait(book.animal()));
            book.cycleKnown(1);
            assertEquals("shiny", book.entry().form());
            assertNotNull(WildlifeRecord.forEntry(book.entry()));
            entries.set(0, new Entry(id, "base", true, WORLD, 2, 9));
            book.refresh(List.copyOf(entries), WORLD);
            book.cycleKnown(1);
            assertEquals("base", book.entry().form());
            assertNull(WildlifeRecord.forEntry(book.entry()));
            book.cycleKnown(-1);
            assertEquals("shiny", book.entry().form());
            assertEquals(2, book.formsFound());
        }
    }
}
