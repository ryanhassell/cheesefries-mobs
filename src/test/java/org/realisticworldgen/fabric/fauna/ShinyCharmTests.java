package org.realisticworldgen.fabric.fauna;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShinyCharmTests {
    @Test void stockingsNeverDisplaceAnyOfTheLegacyManedWolfRolls() {
        String id = "maned_wolf";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertTrue(WildlifeMorphs.legacyRoll(id));
        assertEquals("High stockings", WildlifeMorphs.label(id, "field_a"));
        assertEquals("Dark throat", WildlifeMorphs.label(id, "shiny"));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        assertEquals("*", FieldMarks.get(id, "field_a").host());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);

        for (long word : new long[]{0x714752, 0x1111222233334444L}) {
            for (int i = 0; i < 1000; i++) {
                var uuid = new UUID(word, i);
                assertEquals(i, ShinyCharm.roll(uuid, WildlifeMorphs.legacyRoll(id)));
                assertEquals(i >= 4, ShinyCharm.manedWolfFieldCandidate(uuid));
            }
        }
        // All four would win an ordinary draw, including all three possible charm promotions.
        for (int low : new int[]{18000, 11001, 17002, 20003})
            assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x714752, low)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x714752, 4)));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x714752, 29)));
        // No surviving warm or pale slot to protect, unlike the zebra.
        var extra = new UUID(0x714752, 77);
        assertEquals(1, ExtraCoats.ordinary(extra));
        assertTrue(ShinyCharm.manedWolfFieldCandidate(extra));
        assertEquals(9, ShinyCharm.freshFieldChoice(extra));
    }

    @Test void darkPorcupineRumpsStayOrdinaryAcrossAllCharmThresholds() {
        checkOrdinaryDraw("crested_porcupine", "Dark rump stripe", 0x504f5243, 19000, 8001, 4002, 14003, 2004);
    }

    @Test void whiteTippedAardvarkTailsStayOrdinaryAcrossAllCharmThresholds() {
        checkOrdinaryDraw("aardvark", "White-tipped tail", 0x41415244, 2000, 46001, 20002, 16003, 2004);
    }

    @Test void steppedOilbirdSpotsStayOrdinaryAcrossAllCharmThresholds() {
        checkOrdinaryDraw("oilbird", "Stepped wing spots", 0x4f494c42, 55000, 8001, 5002, 15003, 3004);
    }

    private static void checkOrdinaryDraw(String id, String label, long high, int... marked) {
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals(label, WildlifeMorphs.label(id, "field_a"));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertNull(RarePattern.get(id));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        for (int roll = 0; roll < marked.length; roll++) {
            var hit = new UUID(high, marked[roll]);
            var miss = new UUID(high, roll);
            assertEquals(roll, ShinyCharm.roll(hit, false));
            assertEquals(roll, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void saigaStripesUseOnlyTheIndependentOrdinaryDraw() {
        String id = "saiga";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("Narrow back stripe", WildlifeMorphs.label(id, "field_a"));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertNull(RarePattern.get(id));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {0, 12001, 21002, 3, 1004};
        int[] misses = {1000, 1, 2, 1003, 4};
        for (int roll = 0; roll < hits.length; roll++) {
            var marked = new UUID(0x53414947, hits[roll]);
            var plain = new UUID(0x53414947, misses[roll]);
            assertEquals(roll, ShinyCharm.roll(marked, false));
            assertEquals(roll, ShinyCharm.roll(plain, false));
            assertEquals(9, ShinyCharm.generatedFieldChoice(marked, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(plain, false));
        }
    }

    @Test void bisonCapesNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "bison";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Straw shoulder cape", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x4249534f, 15)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x4249534f, 0)));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }


    @Test void generatedRhinoRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x5248494e, hit ? 4 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("white_rhinoceros", value));
        }
    }

    @Test void generatedBisonRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x4249534f, hit ? 15 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("bison", value));
        }
    }

    @Test void moleStreaksNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "mole";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Buff belly streak", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x4d4f4c45, 8)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x4d4f4c45, 0)));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }


    @Test void generatedMoleRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x4d4f4c45, hit ? 8 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("mole", value));
        }
    }

    @Test void snowshoeHareBlazesNeedAnExplicitOrdinaryDraw() {
        String id = "snowshoe_hare";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Forehead blaze", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x48415245, 6)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x48415245, 0)));
    }

    @Test void generatedSnowshoeHareRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x48415245, hit ? 6 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("snowshoe_hare", value));
        }
    }

    @Test void kangarooBandsNeedAnExplicitOrdinaryDraw() {
        String id = "red_kangaroo";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Tail bands", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x524f4f, 20)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x524f4f, 0)));
    }

    @Test void generatedKangarooRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x524f4f, hit ? 20 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("red_kangaroo", value));
        }
    }

    @Test void albatrossWedgeNeedsAnExplicitOrdinaryDraw() {
        String id = "wandering_albatross";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("White wing wedges", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        assertTrue(WildlifeMorphs.hasBaseMarking(id));
        // Journal control and marked bird have different identities from the reload test.
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x4352414e, 2)));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x4352414e, 4)));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x4352414e, 1)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x4352414e, 0)));
    }

    @Test void generatedAlbatrossRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x4352414e, hit ? 1 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("wandering_albatross", value));
        }
    }

    @Test void forkedStripesUseOnlyFreshUnmarkedZebrasOutsideTheCharmWindow() {
        String id = "plains_zebra";
        assertEquals(List.of("base", "warm", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertTrue(WildlifeMorphs.legacyRoll(id));
        assertEquals("Forked flank stripes", WildlifeMorphs.label(id, "field_a"));
        assertEquals("plains_zebra.warm", WildlifeMorphs.skinPalette(id, "warm").design());
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 1 ? "warm" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);

        // All four of the old rare outcomes win the field draw here. None may use it.
        for (int low : new int[]{18000, 11001, 17002, 20003, 77}) {
            var uuid = new UUID(0x714752, low);
            assertEquals(9, ShinyCharm.freshFieldChoice(uuid));
            assertFalse(ShinyCharm.zebraFieldCandidate(uuid));
        }
        for (int low : new int[]{4, 29, 97}) {
            var uuid = new UUID(0x714752, low);
            assertTrue(ShinyCharm.zebraFieldCandidate(uuid));
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, true)));
            assertEquals(low == 4 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void southernZebrasKeepTheRareAndCharmWindowAndEveryExistingFork() {
        for (boolean charmed : new boolean[]{false, true}) {
            int rare = 0, changed = 0, checked = 0;
            var local = new HashSet<String>();
            var ordinary = new HashSet<String>();
            for (int low = 0; low < 16000; low++) {
                var id = new UUID(0x714752, low);
                int residue = low % 1000;
                boolean eligible = ShinyCharm.zebraFieldCandidate(id);
                assertEquals(residue >= 4 && ExtraCoats.ordinary(id) != 1, eligible);
                byte before = ShinyCharm.natural(id, true), after = before;
                if (eligible) {
                    before = ShinyCharm.freshFieldChoice(id);
                    assertEquals(before, ShinyCharm.zebraChoice(id, () -> false));
                    boolean[] sampled = {false};
                    after = ShinyCharm.zebraChoice(id, () -> {
                        assertFalse(sampled[0]);
                        sampled[0] = true;
                        return true;
                    });
                    if (sampled[0]) checked++;
                    if (before != after) {
                        assertEquals(8, before);
                        assertEquals(1, after);
                        changed++;
                    }
                } else if (charmed && ShinyCharm.bonusCandidate(RareCoat.roll(id))) {
                    before = after = ShinyCharm.SHINY;
                }
                assertEquals(residue < (charmed ? 4 : 1), after == ShinyCharm.SHINY);
                if (after == ShinyCharm.SHINY) rare++;
                ordinary.add(WildlifeMorphs.rolledForm("plains_zebra", before));
                local.add(WildlifeMorphs.rolledForm("plains_zebra", after));
            }
            assertEquals(charmed ? 64 : 16, rare);
            assertTrue(changed > 0);
            assertEquals(changed, checked);
            assertEquals(Set.of("base", "warm", "field_a", "shiny"), ordinary);
            assertEquals(ordinary, local);
        }
    }

    @Test void catfishSpotsOnlyUseTheNormalBandAndLeavePiebaldAndCharmDrawsAlone() {
        String id = "catfish";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertEquals("Scattered ink spots", WildlifeMorphs.label(id, "field_a"));
        assertEquals("Piebald", WildlifeMorphs.label(id, "shiny"));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        for (String form : List.of("field_a", "shiny")) assertEquals("*", FieldMarks.get(id, form).host());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);
        for (float scale : new float[]{.8F, 1F, 1.2F}) assertTrue(CatfishRules.normalScale(scale));
        for (float scale : new float[]{Math.nextDown(.8F), Math.nextUp(1.2F), 1.3F, 1.6F, 2F, 2.6F, Float.NaN})
            assertFalse(CatfishRules.normalScale(scale));
        int roll = 0;
        for (int low : new int[]{39001, 8000, 8003, 12002, 42005}) {
            var idHit = new UUID(0x143415446L, low);
            assertEquals(9, ShinyCharm.freshFieldChoice(idHit));
            assertEquals(roll, ShinyCharm.roll(idHit, false));
            assertEquals(roll == 4, ShinyCharm.standardFieldCandidate(idHit));
            roll++;
        }
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x143415446L, 5)));
    }

    @Test void sharkCapLeavesTheStandardPiebaldDrawAndFullCharmWindowAlone() {
        String id = "reef_shark";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertEquals("Deep dorsal cap", WildlifeMorphs.label(id, "field_a"));
        assertEquals("Piebald", WildlifeMorphs.label(id, "shiny"));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        for (String form : List.of("field_a", "shiny")) assertEquals("*", FieldMarks.get(id, form).host());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);
        // All five would draw the new cap. Only the last clears the protected window.
        int roll = 0;
        for (int low : new int[]{29001, 0, 13003, 11002, 37005}) {
            var uuid = new UUID(0x152454546L, low);
            assertEquals(9, ShinyCharm.freshFieldChoice(uuid));
            assertEquals(roll, ShinyCharm.roll(uuid, false));
            assertEquals(roll == 4, ShinyCharm.standardFieldCandidate(uuid));
            roll++;
        }
    }

    @Test void brookTroutMarblingDoesNotTakeAnAuroraOrCharmRoll() {
        String id = "brook_trout";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        assertEquals("Golden marbling", WildlifeMorphs.label(id, "field_a"));
        assertEquals("Aurora trout", WildlifeMorphs.label(id, "shiny"));
        for (String form : List.of("field_a", "shiny")) assertEquals("*", FieldMarks.get(id, form).host());
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);
        int natural = 0, protectedRolls = 0;
        for (int low = 0; low < 1000; low++) {
            var uuid = new UUID(0x42524f4f, low);
            if (ShinyCharm.natural(uuid, false) == ShinyCharm.SHINY) natural++;
            if (!ShinyCharm.standardFieldCandidate(uuid)) protectedRolls++;
            assertEquals(low >= 4, ShinyCharm.standardFieldCandidate(uuid));
        }
        assertEquals(1, natural);
        assertEquals(4, protectedRolls);
        for (int low : new int[]{6000, 3001, 7002, 15003, 7004})
            assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x42524f4f, low)));
    }

    @Test void sableKeepsTheExistingSilverTipsAndTheirWholeCharmWindow() {
        String id = "sable";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        assertEquals("*", FieldMarks.get(id, "field_a").host());
        assertEquals("Buff with dark stripe", WildlifeMorphs.label(id, "field_a"));
        assertEquals("Silver-tipped", WildlifeMorphs.label(id, "shiny"));
        assertEquals("sable.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        assertEquals("sable", WildlifeMorphs.skinPalette(id, "shiny").design());
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);

        // Each protected UUID would win the separate field draw.
        for (int low : new int[]{18000, 11001, 17002, 20003}) {
            var uuid = new UUID(0x714752, low);
            assertEquals(9, ShinyCharm.freshFieldChoice(uuid));
            assertFalse(ShinyCharm.standardFieldCandidate(uuid));
        }
        for (int low : new int[]{4, 29, 97}) {
            var uuid = new UUID(0x714752, low);
            assertTrue(ShinyCharm.standardFieldCandidate(uuid));
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
            assertEquals(low == 4 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void hedgehogBrowsUseOnlyTheNewOrdinarySlot() {
        String id = "hedgehog";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertEquals("Dark brow", WildlifeMorphs.label(id, "field_a"));
        assertEquals("hedgehog.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        assertNull(WildlifeMorphs.skinPalette(id, "base"));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));

        // Even a natural rare UUID or a charm-eligible UUID has no rare slot here.
        for (int low : new int[]{18000, 11001, 17002, 20003, 4, 29}) {
            var uuid = new UUID(0x714752, low);
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
            assertEquals(low == 4 ? "base" : "field_a",
                    WildlifeMorphs.rolledForm(id, ShinyCharm.freshFieldChoice(uuid)));
        }
    }

    @Test void broadLyrebirdBarsUseOnlyTheNewOrdinarySlot() {
        String id = "superb_lyrebird";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertEquals("Broad bars", WildlifeMorphs.label(id, "field_a"));
        assertEquals("superb_lyrebird.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        assertNull(WildlifeMorphs.skinPalette(id, "base"));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));

        // Even a natural rare UUID or a charm-eligible UUID has no rare slot here.
        for (int low : new int[]{18000, 11001, 17002, 20003, 4, 29}) {
            var uuid = new UUID(0x714752, low);
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
            assertEquals(low == 4 ? "base" : "field_a",
                    WildlifeMorphs.rolledForm(id, ShinyCharm.freshFieldChoice(uuid)));
        }
    }

    @Test void yellowScuteCentersUseOnlyTheNewOrdinarySlot() {
        String id = "desert_tortoise";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertEquals("Yellow centers", WildlifeMorphs.label(id, "field_a"));
        assertEquals("desert_tortoise.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        assertNull(WildlifeMorphs.skinPalette(id, "base"));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        for (int raw = -1; raw <= 13; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));

        // Even a natural rare UUID or a charm-eligible UUID has no rare slot here.
        for (int low : new int[]{18000, 11001, 17002, 20003, 4, 29}) {
            var uuid = new UUID(0x714752, low);
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
            assertEquals(low == 4 ? "base" : "field_a",
                    WildlifeMorphs.rolledForm(id, ShinyCharm.freshFieldChoice(uuid)));
        }
    }

    @Test void splitStripesHaveTheirOwnNonLegacySlotAndAnIndependentDraw() {
        String id = "tiger";
        assertEquals(List.of("taiga", "jungle", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertEquals("jungle", FieldMarks.get(id, "field_a").host());
        assertEquals("Split flank stripes", WildlifeMorphs.label(id, "field_a"));
        assertEquals("tiger.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        assertEquals("tiger", WildlifeMorphs.skinPalette(id, "shiny").design());
        assertFalse(WildlifeMorphs.legacyRoll(id));
        for (int raw = -1; raw <= 10; raw++) {
            assertEquals(raw == 9 ? "field_a" : raw == 3 ? "shiny" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) raw), "slot " + raw);
        }
        int[] hits = {18000, 11001, 17002, 20003, 7004, 2005};
        for (int i = 0; i < hits.length; i++) {
            var yes = new UUID(0x714752, hits[i]);
            var no = new UUID(0x714752, i);
            assertEquals(i, ShinyCharm.roll(yes, false));
            assertEquals(i, ShinyCharm.roll(no, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(yes));
            assertEquals(8, ShinyCharm.freshFieldChoice(no));
        }
    }

    @Test void fourOutcomesOfOneThousandWithNoBiasFromTheSexBit() {
        for (boolean legacy : new boolean[]{false, true}) {
            var parity = new HashSet<Integer>();
            for (int high = 0; high < 40; high++) {
                int baseline = 0, withCharm = 0;
                for (int i = 0; i < 1000; i++) {
                    // Enumerate a complete group in the low-word permutation.
                    long bits = (1000L * high + i) ^ (legacy ? 0 : high);
                    var id = new UUID(((long) high << 32) | 0x4123, Long.MIN_VALUE | bits);
                    var candidate = ShinyCharm.bonusCandidate(ShinyCharm.roll(id, legacy));
                    boolean shiny = ShinyCharm.natural(id, legacy) == ShinyCharm.SHINY;
                    if (legacy) assertEquals(RareCoat.present(id), shiny);
                    if (shiny) {
                        baseline++;
                        parity.add((int) (bits & 1));
                        assertFalse(candidate);
                    }
                    if (shiny || candidate) withCharm++;
                }
                assertEquals(1, baseline);
                assertEquals(4, withCharm);
            }
            if (!legacy) assertEquals(Set.of(0, 1), parity);
        }
    }

    private static UUID winner(UUID animal, List<UUID> players) {
        return players.stream().reduce((a,b) -> ShinyCharm.preferred(animal, a, b) ? a : b).orElseThrow();
    }

    @Test void oneUniformWinnerAmongPlayersEvenForConsecutiveCandidateIds() {
        var players = List.of(new UUID(1,2), new UUID(3,4), new UUID(5,6), new UUID(7,8));
        int[] selected = new int[4];
        for (int i = 0; i < 20000; i++) {
            var animal = new UUID(i, 1000L * i + 1 + i % 3);
            var first = winner(animal, players);
            assertEquals(first, winner(animal, players.reversed()));
            selected[players.indexOf(first)]++;
        }
        for (int count : selected) assertTrue(count > 4600 && count < 5400, "winner count " + count);
    }

    @Test void onlyExplicitLegacyEntriesCanLackANewRarePalette() {
        var old = Set.of("astral_bell", "atlantic_puffin", "basalt_sentinel", "beaver", "brown_bear",
                "chorus_oracle", "frostling", "furnace_maw", "geode_mimic", "jaguar", "maned_wolf",
                "opossum", "plains_zebra", "pyre_wisp", "rift_bound", "soul_lantern", "squirrel",
                "star_weaver", "tapir", "veilwing", "yak");
        var bespoke = Set.of("beaver", "frostling", "jaguar", "maned_wolf", "opossum", "plains_zebra", "tapir", "yak");
        var legacy = new HashSet<String>();
        int vanilla = 0;
        for (var row : WildlifeMorphs.forms().entrySet()) {
            var species = row.getKey();
            var forms = row.getValue();
            boolean minecraft = species.startsWith("minecraft_");
            if (minecraft) vanilla++;
            assertFalse(forms.isEmpty(), species);
            var names = new HashSet<String>();
            for (String form : forms) {
                String name = WildlifeChecklist.label(species + "." + form);
                assertFalse(name.isBlank(), species + "." + form);
                assertTrue(names.add(name), "duplicate visible form name " + species + " " + name);
            }
            if (WildlifeMorphs.legacyRoll(species)) legacy.add(species);
            var rare = WildlifeMorphs.palette(species, "shiny");
            if (forms.contains("shiny")) {
                assertEquals("shiny", forms.getLast(), species);
                assertNotNull(FieldMarks.get(species, "shiny"), species);
                if (bespoke.contains(species)) {
                    assertNull(rare, species);
                } else {
                    assertNotNull(rare, species);
                    assertEquals(species, rare.design());
                    assertEquals(RarePattern.get(species).body(), rare, species);
                }
            } else {
                assertNull(rare, species);
                assertNull(FieldMarks.get(species, "shiny"), species);
                assertFalse(WildlifeMorphs.legacyRoll(species), species);
            }
            String a = minecraft ? "real_a" : "warm";
            String b = minecraft ? "real_b" : "pale";
            assertNull(WildlifeMorphs.palette(species, "base"), species);
            for (String slot : List.of(a, b)) {
                var palette = WildlifeMorphs.palette(species, slot);
                if (forms.contains(slot)) {
                    assertNotNull(palette, species + "." + slot);
                    assertEquals(species + "." + slot, palette.design());
                } else {
                    assertNull(palette, species + "." + slot);
                }
            }
            if (forms.contains(a) && forms.contains(b)) {
                assertNotEquals(WildlifeMorphs.palette(species, a), WildlifeMorphs.palette(species, b), species);
            }
        }
        assertEquals(old, legacy);
        assertEquals(44, vanilla);
        assertTrue("piebald".equalsIgnoreCase(FieldMarks.get("beaver", "shiny").label()));
        var previousBeaver = new UUID(1L << 32, Long.MIN_VALUE + 1000);
        assertEquals(ShinyCharm.SHINY, ShinyCharm.natural(previousBeaver, WildlifeMorphs.legacyRoll("beaver")));
        assertNotEquals(ShinyCharm.SHINY, ShinyCharm.natural(previousBeaver, false));
        for (String species : List.of("smoldered", "embered", "quicksilver_lurker",
                "minecraft_copper_golem", "minecraft_iron_golem", "minecraft_snow_golem", "minecraft_skeleton_horse")) {
            assertEquals(List.of("base"), WildlifeMorphs.forms().get(species), species);
        }
    }

    @Test void onlyExplicitFieldBytesCanRestoreAMinecraftRoll() {
        assertEquals(0, ShinyCharm.fieldResult(null));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
            int expected = raw >= 4 && raw <= 7 ? raw - 4 : 0;
            assertEquals(expected, ShinyCharm.fieldResult((byte) raw), "stored byte " + raw);
        }
    }

    @Test void adultBeeSideSpotsUseOnlyTheFirstOrdinarySlot() {
        String species = "minecraft_bee";
        assertEquals(List.of("base", "real_a"), WildlifeMorphs.forms().get(species));
        var mark = FieldMarks.get(species, "real_a");
        assertEquals("base", mark.host());
        assertFalse(mark.lore());
        assertEquals("https://www.mdpi.com/2075-4450/15/4/213", mark.reference());
        assertEquals(1, ShinyCharm.fieldOrdinary(species, new UUID(0x7123, 9)));
        assertEquals(0, ShinyCharm.fieldOrdinary(species, new UUID(0x7123, 11)));
        for (byte stored = 0; stored <= 7; stored++) {
            assertEquals(stored == 5 ? "real_a" : "base",
                    WildlifeMorphs.rolledForm(species, ShinyCharm.fieldResult(stored)));
        }
    }

    @Test void shortShellBandsUseOnlyTheFirstFreshOrdinarySlot() {
        String species = "minecraft_nautilus";
        assertEquals(List.of("base", "real_a"), WildlifeMorphs.forms().get(species));
        var marks = FieldMarks.get(species, "real_a");
        assertEquals("base", marks.host());
        assertEquals("https://doi.org/10.3897/zookeys.1143.84427", marks.reference());
        assertFalse(marks.lore());
        assertEquals(1, ShinyCharm.fieldOrdinary(species, new UUID(0x7123, 9)));
        assertEquals(0, ShinyCharm.fieldOrdinary(species, new UUID(0x7123, 11))); // unused B
        for (byte stored = 0; stored <= 7; stored++) {
            assertEquals(stored == 5 ? "real_a" : "base",
                    WildlifeMorphs.rolledForm(species, ShinyCharm.fieldResult(stored)));
        }
    }

    @Test void spottedBlanketIsOneOrdinaryMuleSlotOnly() {
        String species = "minecraft_mule";
        assertEquals(List.of("base", "real_a"), WildlifeMorphs.forms().get(species));
        var mark = FieldMarks.get(species, "real_a");
        assertEquals("base", mark.host());
        assertFalse(mark.lore());
        assertEquals("real_a", WildlifeMorphs.rolledForm(species, (byte) 1));
        assertEquals("base", WildlifeMorphs.rolledForm(species, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.SHINY));
        assertEquals(1, ShinyCharm.fieldOrdinary(species, new UUID(0x6d756c65L, 36)));
        assertEquals(0, ShinyCharm.fieldOrdinary(species, new UUID(0x6d756c65L, 10)));
    }

    @Test void radiatingShellIsOneOrdinaryDrawOnTheNativeHost() {
        String species = "minecraft_turtle";
        assertEquals(List.of("base", "real_a"), WildlifeMorphs.forms().get(species));
        var mark = FieldMarks.get(species, "real_a");
        assertEquals("base", mark.host());
        assertFalse(mark.lore());
        assertEquals("real_a", WildlifeMorphs.rolledForm(species, (byte) 1));
        assertEquals("base", WildlifeMorphs.rolledForm(species, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.SHINY));
        // One fixture per ordinary draw, in order from A and B through the unused slots.
        int[] low = {9, 11, 54, 33, 30, 1, 2, 0, 7, 3, 4, 19, 10, 12, 17, 5};
        for (int i = 0; i < low.length; i++) {
            var id = new UUID(0x7123, low[i]);
            assertEquals(i == 0 ? 1 : 0, ShinyCharm.fieldOrdinary(species, id));
            assertEquals(i == 0 ? 1 : 0, ShinyCharm.generatedChoice(species, id, false));
        }
    }

    @Test void maskedFrogHasOnlyOneOrdinarySlotOnTemperate() {
        String species = "minecraft_frog";
        assertEquals(List.of("temperate", "warm", "cold", "real_a"), WildlifeMorphs.forms().get(species));
        assertEquals("temperate", FieldMarks.get(species, "real_a").host());
        assertEquals("real_a", WildlifeMorphs.rolledForm(species, (byte) 1));
        assertEquals("base", WildlifeMorphs.rolledForm(species, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.SHINY));
        for (byte old = 0; old <= 3; old++) {
            assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.fieldResult(old)));
        }
        assertEquals(1, ShinyCharm.fieldOrdinary(species, new UUID(0xf409, 16000)));
        assertEquals(0, ShinyCharm.fieldOrdinary(species, new UUID(0xf409, 1031)));
    }

    @Test void brownHorseBAppendsOneSlotWithoutReusingTheNativeDarkBrownIndex() {
        String species = "minecraft_horse";
        assertEquals(List.of("white", "creamy", "chestnut", "brown", "black", "gray", "dark_brown",
                "real_a", "real_b"), WildlifeMorphs.forms().get(species));
        for (String extra : List.of("real_a", "real_b")) assertEquals("brown", FieldMarks.get(species, extra).host());
        assertEquals("real_a", WildlifeMorphs.rolledForm(species, (byte) 1));
        assertEquals("real_b", WildlifeMorphs.rolledForm(species, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm(species, ShinyCharm.SHINY));
        assertEquals("base", WildlifeMorphs.rolledForm(species, (byte) 6));
    }

    @Test void freshCowAndFoxDrawsLeaveUnusedSixteenthsNativeAndRarityIndependent() {
        assertEquals(1, ShinyCharm.fieldOrdinary("minecraft_horse", new UUID(0x7123, 5301)));
        assertEquals(2, ShinyCharm.fieldOrdinary("minecraft_horse", new UUID(0x7123, 5364)));
        assertEquals(0, ShinyCharm.fieldOrdinary("minecraft_horse", new UUID(0x7123, 5000)));
        String cow = "minecraft_cow", fox = "minecraft_fox";
        assertEquals(List.of("temperate", "warm", "cold", "real_a", "real_b", "shiny"), WildlifeMorphs.forms().get(cow));
        assertEquals(List.of("red", "snow", "real_a", "shiny"), WildlifeMorphs.forms().get(fox));
        for (String form : List.of("real_a", "real_b", "shiny")) {
            assertEquals("temperate", FieldMarks.get(cow, form).host());
        }
        for (String form : List.of("real_a", "shiny")) assertEquals("red", FieldMarks.get(fox, form).host());
        assertEquals("real_a", WildlifeMorphs.rolledForm(cow, (byte) 1));
        assertEquals("real_b", WildlifeMorphs.rolledForm(cow, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm(fox, (byte) 2));
        assertEquals("base", WildlifeMorphs.rolledForm("minecraft_chicken", ShinyCharm.SHINY));

        // Count the common draw before rare precedence. An absent second slot must never feed the first.
        int[] cattle = new int[3], foxes = new int[3];
        int rare = 0;
        var overlaps = new HashSet<Byte>();
        for (int i = 0; i < 64_000; i++) {
            var id = new UUID(0x4000L, Long.MIN_VALUE | i);
            byte c = ShinyCharm.fieldOrdinary(cow, id);
            byte f = ShinyCharm.fieldOrdinary(fox, id);
            assertEquals(c, ShinyCharm.fieldOrdinary("minecraft_horse", id));
            assertEquals(f, ShinyCharm.fieldOrdinary("minecraft_mule", id));
            assertEquals(f, ShinyCharm.fieldOrdinary("minecraft_frog", id));
            assertEquals(c, ShinyCharm.fieldOrdinary("minecraft_chicken", id));
            assertEquals(0, ShinyCharm.fieldOrdinary("minecraft_bat", id));
            cattle[c]++;
            foxes[f]++;
            assertEquals(c == 2 ? 0 : c, f);
            if (ShinyCharm.roll(id, false) == 0) {
                rare++;
                overlaps.add(c);
            }
        }
        assertEquals(64, rare);
        assertEquals(Set.of((byte) 0, (byte) 1, (byte) 2), overlaps);
        for (int count : new int[]{cattle[1], cattle[2], foxes[1]}) {
            assertTrue(Math.abs(count - 4_000) < 400, "expected one in sixteen, got " + count);
        }
        assertEquals(0, foxes[2]);
        assertEquals(cattle[0] + cattle[2], foxes[0]);
    }

    @Test void iconIsLinkedAndRecipeUnlocksOnTheStar() throws IOException {
        var assets = "/assets/realistic_worldgen/";
        try (var in = getClass().getResourceAsStream(assets + "textures/item/shiny_charm.png")) {
            var icon = ImageIO.read(in);
            assertEquals(16, icon.getWidth());
            assertEquals(16, icon.getHeight());
            assertEquals(0, icon.getRGB(0, 0));
        }
        for (var file : List.of("items/shiny_charm.json", "models/item/shiny_charm.json")) {
            assertTrue(json(assets + file).contains("realistic_worldgen:item/shiny_charm"));
        }
        var recipe = JsonParser.parseString(json("/data/realistic_worldgen/recipe/shiny_charm.json")).getAsJsonObject();
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals(JsonParser.parseString("[\"SGS\",\"GNG\",\" G \"]"), recipe.get("pattern"));
        var key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:string", key.get("S").getAsString());
        assertEquals("minecraft:gold_ingot", key.get("G").getAsString());
        assertEquals("minecraft:nether_star", key.get("N").getAsString());
        var result = recipe.getAsJsonObject("result");
        assertEquals("realistic_worldgen:shiny_charm", result.get("id").getAsString());
        assertEquals(1, result.get("count").getAsInt());
        String unlock = json("/data/realistic_worldgen/advancement/recipes/tools/shiny_charm.json");
        assertTrue(unlock.contains("minecraft:nether_star"));
        assertTrue(unlock.contains("realistic_worldgen:shiny_charm"));
        assertTrue(json(assets + "lang/en_us.json").contains("item.realistic_worldgen.shiny_charm"));
    }

    private String json(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).toString();
        }
    }

    @Test void brokenStripeIsIndependentAndNeverReplacesTheWhiteBlaze() {
        String id = "red_deer";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        assertEquals("Broken dorsal stripe", WildlifeMorphs.label(id, "field_a"));
        assertEquals("White blaze", WildlifeMorphs.label(id, "shiny"));
        assertEquals("*", FieldMarks.get(id, "field_a").host());
        assertEquals("red_deer", WildlifeMorphs.skinPalette(id, "shiny").design());
        for (int slot = -1; slot <= 12; slot++)
            assertEquals(slot == 3 ? "shiny" : slot == 9 ? "field_a" : "base",
                    WildlifeMorphs.rolledForm(id, (byte) slot), "slot " + slot);
        // Same standard rare draws 0..5 with both outcomes of the independent field draw.
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(i == 0 ? 3 : 9, ShinyCharm.generatedFieldChoice(hit, true));
            assertEquals(i == 0 ? 3 : 8, ShinyCharm.generatedFieldChoice(miss, true));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void pinkFeetAndWhiteNoseKeepTheirIndependentOrdinaryDraw() {
        for (String id : List.of("hippo", "reindeer")) {
            boolean hippo = id.equals("hippo");
            var entry = FieldMarks.get(id, "field_a");
            assertEquals(hippo ? List.of("base", "field_a", "shiny") : List.of("base", "field_a"),
                    WildlifeMorphs.forms().get(id));
            assertEquals("base", entry.host());
            assertEquals(hippo ? "Pink feet" : "White nose", entry.label());
            assertEquals(entry.label(), WildlifeMorphs.label(id, "field_a"));
            assertFalse(entry.lore() || entry.relative());
            if (hippo) {
                assertEquals("Freckled pink", RarePattern.get(id).label());
                assertEquals("base", FieldMarks.get(id, "shiny").host());
                assertEquals("hippo", WildlifeMorphs.skinPalette(id, "shiny").design());
                assertFalse(WildlifeMorphs.legacyRoll(id));
            } else {
                assertNull(RarePattern.get(id));
                assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
            }
            for (var old : List.of("base", "warm", "pale"))
                assertNull(WildlifeMorphs.skinPalette(id, old));
            var coat = WildlifeMorphs.skinPalette(id, "field_a");
            assertEquals(id + ".field_a", coat.design());
            assertEquals(0, coat.strength());
            for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
                byte choice = hippo ? ShinyCharm.hippoCoat((byte) raw) : (byte) raw;
                assertEquals(raw == 9 ? "field_a" : hippo && raw == 14 ? "shiny" : "base",
                        WildlifeMorphs.rolledForm(id, choice), id + " raw " + raw);
            }
            assertEquals(0, ShinyCharm.hippoCoat(null));
            // Both ordinary outcomes at the natural rare residue and at all three charm residues.
            int[] hits = hippo ? new int[]{0, 83001, 50002, 5003} : new int[]{28000, 12001, 71002, 33003};
            for (int i = 0; i < hits.length; i++) {
                for (boolean hit : List.of(false, true)) {
                    var uuid = new UUID(hippo ? 0x48495050 : 0x5245494E, hit ? hits[i] : hippo && i == 0 ? 1000 : i);
                    assertEquals(i, ShinyCharm.roll(uuid, false));
                    if (!hippo) for (boolean legacy : List.of(false, true))
                        assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, legacy)));
                    assertEquals(hippo && i == 0 ? 3 : hit ? 9 : 8, ShinyCharm.generatedFieldChoice(uuid, hippo));
                    assertEquals(hit ? 9 : 8, ShinyCharm.freshFieldChoice(uuid));
                }
            }
        }
    }

    @Test void redPandaNeverInheritsAnOldCoatOrARareSlot() {
        String id = "red_panda";
        var forms = WildlifeMorphs.forms().get(id);
        boolean active = forms.contains("field_a");
        assertEquals(active ? List.of("base", "field_a") : List.of("base"), forms);
        assertNull(RarePattern.get(id));
        assertEquals(active, FieldMarks.get(id, "field_a") != null);
        if (active) {
            assertEquals("base", FieldMarks.get(id, "field_a").host());
            assertEquals(id + ".field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        }
        for (int i = Byte.MIN_VALUE; i <= Byte.MAX_VALUE; i++) {
            assertEquals(active && i == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) i));
        }
    }

    @Test void freshChameleonsHaveOneIndependentOrdinarySlot() {
        String id = "dwarf_chameleon";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        assertEquals("Fynbos", WildlifeMorphs.label(id, "field_a"));
        assertEquals(id + ".field_a", WildlifeMorphs.palette(id, "field_a").design());
        assertNull(RarePattern.get(id));
        for (int i = Byte.MIN_VALUE; i <= Byte.MAX_VALUE; i++) {
            assertEquals(i == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) i));
        }
        var historical = new HashSet<Byte>();
        int hits = 0;
        for (int i = 0; i < 4096; i++) {
            var uuid = new UUID(0x7123, i);
            byte fallback = ShinyCharm.natural(uuid, false);
            historical.add(fallback);
            assertEquals("base", WildlifeMorphs.rolledForm(id, fallback));
            boolean first = ShinyCharm.fieldOrdinary("minecraft_cow", uuid) == 1;
            assertEquals(first ? 9 : 8, ShinyCharm.freshFieldChoice(uuid));
            if (first) hits++;
        }
        assertEquals(Set.of((byte) 0, (byte) 1, (byte) 2, (byte) 3), historical);
        assertTrue(hits > 0 && hits < 4096);
    }

    @Test void gemsbokMaskNeedsAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "gemsbok";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Broad cheek bars", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
        }
    }

    @Test void lionSpotsNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "lion";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Retained spots", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void mountainGoatStripesNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "mountain_goat";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Brown back stripe", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x474f4154, 39)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x474f4154, 0)));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void thornyDevilSaddlesNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "thorny_devil";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Split saddles", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void marmotSnoutNeedsAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "marmot";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Rusty snout", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
        }
    }

    @Test void twinTusksNeedANewDecisionBeforeTheShoulderSpotDraw() {
        String id = "narwhal";
        assertEquals(List.of("base", "field_a", "shiny"), WildlifeMorphs.forms().get(id));
        assertFalse(WildlifeMorphs.legacyRoll(id));
        assertEquals("Pale shoulder spot", WildlifeMorphs.label(id, "field_a"));
        var rare = FieldMarks.get(id, "shiny");
        assertEquals("base", rare.host());
        assertFalse(rare.lore() || rare.relative());
        assertEquals("Two-tusked", rare.label());
        assertEquals(rare.label(), RarePattern.get(id).label());
        assertEquals("https://onlinelibrary.wiley.com/doi/full/10.1002/ece3.72376", rare.reference());
        assertEquals("narwhal", WildlifeMorphs.skinPalette(id, "shiny").design());
        assertEquals("narwhal.field_a", WildlifeMorphs.skinPalette(id, "field_a").design());
        for (var old : List.of("base", "warm", "pale")) assertNull(WildlifeMorphs.skinPalette(id, old));
        assertEquals(0, ShinyCharm.narwhalCoat(null));

        // Exercise every standard residue, including hits and misses of the ordinary draw.
        int natural = 0, withCharm = 0;
        for (int low = 0; low < RareCoat.ODDS; low++) {
            var uuid = new UUID(0x4e415257, low);
            long roll = ShinyCharm.roll(uuid, false);
            byte generated = ShinyCharm.generatedFieldChoice(uuid, true);
            assertEquals(roll == 0 ? ShinyCharm.SHINY : ShinyCharm.freshFieldChoice(uuid), generated);
            if (generated == ShinyCharm.SHINY) natural++;
            if (generated == ShinyCharm.SHINY || ShinyCharm.bonusCandidate(roll)) withCharm++;
        }
        assertEquals(1, natural);
        assertEquals(4, withCharm);
    }

    @Test void snowyOwlUsesOnlyTheNewOrdinarySlot() {
        String id = "snowy_owl";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.describe(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Barred plumage", entry.label());
        assertTrue(entry.reference().startsWith("https://www.irbc.ie/"));
        assertFalse(entry.lore() || entry.relative());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        // Both would hit an unrelated shiny roll. Only one wins the ordinary draw.
        for (int low : new int[]{0, 17000}) {
            var uuid = new UUID(0x47484152, low);
            assertEquals(ShinyCharm.SHINY, ShinyCharm.natural(uuid, false));
            assertEquals(low == 0 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void bothStoatCoatsAreOrdinaryAndOnlyFreshDrawsCanShowChestnut() {
        var id = "stoat";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("Winter ermine", WildlifeMorphs.label(id, "base"));
        assertEquals("Chestnut", WildlifeMorphs.label(id, "field_a"));
        assertEquals("base", FieldMarks.get(id, "field_a").host());
        for (String form : WildlifeMorphs.forms().get(id)) {
            var mark = FieldMarks.describe(id, form);
            assertTrue(mark.note().contains("black") && mark.note().contains("tail"));
            assertFalse(mark.lore() || mark.relative());
        }
        assertNull(RarePattern.get(id));
        for (String form : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, form));
        assertEquals(0, WildlifeMorphs.skinPalette(id, "field_a").strength());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        for (int low = 0; low < 4096; low++) {
            var uuid = new UUID(0x4c4c414d41L, low);
            boolean alternate = ShinyCharm.freshFieldChoice(uuid) == 9;
            assertEquals(alternate ? 9 : 8, ShinyCharm.stoatChoice(uuid, true));
            assertEquals(alternate ? 8 : 9, ShinyCharm.stoatChoice(uuid, false));
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
        }
    }

    @Test void springbokBandNeedsAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "springbok";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Swept flank band", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
        }
    }

    @Test void gharialBlotchesRequireAnExplicitOrdinaryHit() {
        String id = "gharial";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Tail blotches", entry.label());
        assertFalse(entry.lore() || entry.relative());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        assertEquals(0, WildlifeMorphs.skinPalette(id, "field_a").strength());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        for (int low : new int[]{0, 17000}) {
            var uuid = new UUID(0x47484152, low);
            assertEquals(ShinyCharm.SHINY, ShinyCharm.natural(uuid, false));
            assertEquals("base", WildlifeMorphs.rolledForm(id, ShinyCharm.natural(uuid, false)));
            assertEquals(low == 0 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void brokenBarsUseOnlyTheOrdinaryDrawRegardlessOfTheCharmThreshold() {
        String id = "pupfish";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("Broken bars", FieldMarks.get(id, "field_a").label());
        assertNull(RarePattern.get(id));
        for (int low : new int[]{0, 18000}) {
            var uuid = new UUID(0x714752, low);
            assertEquals(0, ShinyCharm.roll(uuid, false));
            assertEquals(low == 0 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
            assertEquals(low == 0 ? "base" : "field_a",
                    WildlifeMorphs.rolledForm(id, ShinyCharm.generatedFieldChoice(uuid, false)));
        }
    }

    @Test void oceanSunfishCanOnlyRevealPaleClustersOnItsNewSlot() {
        String id = "ocean_sunfish";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var mark = FieldMarks.get(id, "field_a");
        assertEquals("base", mark.host());
        assertEquals("Pale flank clusters", mark.label());
        assertFalse(mark.lore());
        assertNull(RarePattern.get(id));
        assertNull(WildlifeMorphs.skinPalette(id, "base"));
        assertNull(WildlifeMorphs.skinPalette(id, "shiny"));
        assertEquals(0, WildlifeMorphs.skinPalette(id, "field_a").strength());
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
    }

    @Test void pinchedFlankUsesOnlyTheFreshOrdinarySlotEvenOnRareDraws() {
        String id = "spotted_garden_eel";
        assertEquals(List.of("base","field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("base", FieldMarks.get(id,"field_a").host());
        assertEquals("Pinched flank", WildlifeMorphs.label(id,"field_a"));
        assertNull(RarePattern.get(id));
        assertNull(WildlifeMorphs.skinPalette(id,"base"));
        assertNull(WildlifeMorphs.skinPalette(id,"shiny"));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id,(byte)raw));
        for (int low : new int[]{0, 18000}) {
            var uuid = new UUID(0x714752, low);
            assertEquals(0, ShinyCharm.roll(uuid,false));
            assertEquals("base", WildlifeMorphs.rolledForm(id,ShinyCharm.natural(uuid,false)));
            assertEquals(low == 0 ? 8 : 9, ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void seahorseHasOneYellowOnlyFieldSlotIndependentOfHistoricRolls() {
        String id = "seahorse";
        assertEquals(List.of("yellow","brown","orange","field_a"), WildlifeMorphs.forms().get(id));
        assertEquals("yellow", FieldMarks.get(id,"field_a").host());
        assertEquals("Unbanded", WildlifeMorphs.label(id,"field_a"));
        assertNull(RarePattern.get(id));
        for (int i=Byte.MIN_VALUE; i<=Byte.MAX_VALUE; i++)
            assertEquals(i==9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id,(byte)i));
        for (int i=0; i<4096; i++) {
            var uuid = new UUID(0x7123,i);
            assertEquals("base", WildlifeMorphs.rolledForm(id,ShinyCharm.natural(uuid,false)));
            assertEquals(ShinyCharm.fieldOrdinary("minecraft_cow",uuid)==1 ? 9 : 8,
                    ShinyCharm.freshFieldChoice(uuid));
        }
    }

    @Test void rhinoFoldsNeedAnExplicitOrdinaryDrawEvenOnRareThresholds() {
        String id = "white_rhinoceros";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Sweeping cheek folds", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x5248494e, 4)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x5248494e, 0)));
        int[] hits = {7000, 1, 19002, 2003, 12004, 10005};
        for (int i = 0; i < hits.length; i++) {
            var hit = new UUID(0x44454552, hits[i]);
            var miss = new UUID(0x44454552, i == 1 ? 1001 : i);
            assertEquals(i, ShinyCharm.roll(hit, false));
            assertEquals(i, ShinyCharm.roll(miss, false));
            assertEquals(9, ShinyCharm.freshFieldChoice(hit));
            assertEquals(8, ShinyCharm.freshFieldChoice(miss));
            assertEquals(9, ShinyCharm.generatedFieldChoice(hit, false));
            assertEquals(8, ShinyCharm.generatedFieldChoice(miss, false));
        }
    }

    @Test void crabMottlingRequiresItsOwnExplicitOrdinaryDraw() {
        String id = "crab";
        assertEquals(List.of("base", "field_a"), WildlifeMorphs.forms().get(id));
        var entry = FieldMarks.get(id, "field_a");
        assertEquals("base", entry.host());
        assertEquals("Mottled shell", entry.label());
        assertNull(RarePattern.get(id));
        for (var old : List.of("base", "warm", "pale", "shiny"))
            assertNull(WildlifeMorphs.skinPalette(id, old));
        for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++)
            assertEquals(raw == 9 ? "field_a" : "base", WildlifeMorphs.rolledForm(id, (byte) raw));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x43524142, 7)));
        assertEquals(8, ShinyCharm.freshFieldChoice(new UUID(0x43524142, 0)));
        assertEquals(9, ShinyCharm.freshFieldChoice(new UUID(0x43524142, 52)));
        for (var other : List.of("hermit_crab", "mole_crab", "decorator_crab", "yeti_crab_cluster")) {
            assertFalse(WildlifeMorphs.hasBaseMarking(other), other);
            assertNull(WildlifeMorphs.skinPalette(other, "field_a"), other);
        }
    }

    @Test void generatedCrabRowsKeepBothTheHitAndTheMissOnDisk() throws Exception {
        for (boolean hit : new boolean[]{false, true}) {
            var uuid = new UUID(0x43524142, hit ? 7 : 0);
            var rows = new java.util.ArrayList<net.minecraft.nbt.CompoundTag>();
            var row = new net.minecraft.nbt.CompoundTag();
            row.store("UUID", net.minecraft.core.UUIDUtil.CODEC, uuid);
            ShinyCharm.appendGenerated(rows, uuid, ShinyCharm.generatedFieldChoice(uuid, false), () -> rows.add(row));
            var buffer = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.NbtIo.write(row, new java.io.DataOutputStream(buffer));
            var saved = net.minecraft.nbt.NbtIo.read(new java.io.DataInputStream(
                    new java.io.ByteArrayInputStream(buffer.toByteArray())));
            assertEquals(uuid, saved.read("UUID", net.minecraft.core.UUIDUtil.CODEC).orElseThrow());
            var data = saved.getCompoundOrEmpty(net.fabricmc.fabric.api.attachment.v1.AttachmentTarget.NBT_ATTACHMENT_KEY);
            byte value = data.getByteOr(ShinyCharm.COAT_KEY, (byte) -1);
            assertEquals(hit ? 9 : 8, value);
            assertEquals(hit ? "field_a" : "base", WildlifeMorphs.rolledForm("crab", value));
        }
    }

    @Test void pairedTusksAndAnUnspottedCoatHaveIndependentStoredValues() {
        for (String species : java.util.List.of("walrus", "giraffe")) {
            boolean walrus = species.equals("walrus");
            assertEquals(walrus ? java.util.List.of("base", "shiny") : java.util.List.of("base", "warm", "shiny"),
                    WildlifeMorphs.forms().get(species));
            assertFalse(WildlifeMorphs.legacyRoll(species));
            var note = FieldMarks.get(species, "shiny");
            assertFalse(note.lore());
            assertEquals(walrus ? "base" : "*", note.host());
            assertEquals(walrus ? "Paired extra tusks" : "Unspotted", note.label());
            assertEquals(species, WildlifeMorphs.skinPalette(species, "shiny").design());
            assertTrue(note.reference().endsWith(walrus ? "nafa.74.0001.pdf#page=140" : "rare-patternless-giraffe/"));
        }
        assertEquals("Netted lower legs", WildlifeMorphs.label("giraffe", "warm"));
        assertEquals(0, ShinyCharm.walrusCoat(null));
        for (int draw : new int[]{0, 4, 70, 84, 85}) {
            UUID id = new UUID(0, draw);
            boolean netted = draw == 70 || draw == 84;
            assertEquals(netted ? 1 : 0, ShinyCharm.giraffeCoat(null, id));
            for (int raw = Byte.MIN_VALUE; raw <= Byte.MAX_VALUE; raw++) {
                assertEquals(raw == 17 ? ShinyCharm.SHINY : 0, ShinyCharm.walrusCoat((byte) raw));
                boolean oldNetted = raw >= 0 && raw <= 3 ? raw == 1 : netted;
                assertEquals(raw == 18 ? ShinyCharm.SHINY : oldNetted ? 1 : 0,
                        ShinyCharm.giraffeCoat((byte) raw, id), "stored " + raw + " draw " + draw);
            }
        }
    }

    @Test void naturalAndCharmedDrawsWorkForEitherWalrusSexAndPreserveOrdinaryGiraffes() {
        for (int parity = 0; parity < 2; parity++) {
            int natural = 0, charmed = 0, netted = 0;
            for (int draw = 0; draw < 1000; draw++) {
                // Adult walruses use the low bit for sex. Vary the independent high word.
                int high = (draw & 1) ^ parity;
                var id = new UUID((long) high << 32, draw ^ high);
                assertEquals(parity, id.getLeastSignificantBits() & 1);
                long residue = ShinyCharm.roll(id, false);
                assertEquals(draw, residue);
                byte walrus = ShinyCharm.generatedChoice("walrus", id, true);
                byte giraffe = ShinyCharm.generatedChoice("giraffe", id, true);
                assertEquals(draw == 0 ? 3 : 0, walrus);
                assertEquals(draw == 0 ? 3 : draw % 100 >= 70 && draw % 100 < 85 ? 1 : 0, giraffe);
                if (giraffe == 1) netted++;
                if (walrus == ShinyCharm.SHINY) natural++;
                if (walrus == ShinyCharm.SHINY || ShinyCharm.bonusCandidate(residue)) charmed++;
            }
            assertEquals(1, natural);
            assertEquals(4, charmed);
            assertEquals(150, netted);
        }
        // Old UUID-only animals that used the retired third slot still display base.
        assertEquals(0, ShinyCharm.giraffeCoat(null, new UUID(75, 0)));
        assertEquals(1, ShinyCharm.giraffeCoat(null, new UUID(75, 1)));
    }
}
