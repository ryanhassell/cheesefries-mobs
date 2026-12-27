package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShoulderCoatsTests {
    private static CompoundTag parrot(long low) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:parrot");
        tag.putInt("Variant", 0);
        tag.store("UUID", UUIDUtil.CODEC, new UUID(1L << 32, Long.MIN_VALUE + low));
        return tag;
    }

    private static CompoundTag saved(long low, int raw) {
        var bird = parrot(low);
        var data = new CompoundTag();
        data.putByte(ShinyCharm.COAT_KEY, (byte) raw);
        bird.put(AttachmentTarget.NBT_ATTACHMENT_KEY, data);
        return bird;
    }

    @Test void uuidAndRetiredBytesNeverRepaintNativeParrots() {
        assertEquals(List.of("red_blue", "blue", "green", "yellow_blue", "gray", "real_a"),
                WildlifeMorphs.forms().get("minecraft_parrot"));
        // The old UUID fallback would make low word 1 shiny.
        assertEquals(ShinyCharm.SHINY, ShinyCharm.natural(new UUID(1L << 32, Long.MIN_VALUE + 1), false));
        assertEquals(0, ShoulderCoats.mask(parrot(0), parrot(1)));
        assertEquals(0, ShoulderCoats.mask(parrot(1), new CompoundTag()));
        for (int raw : new int[]{-1, 0, 1, 2, 3, 4, 8, 127}) {
            assertEquals(0, ShoulderCoats.mask(saved(0, raw), saved(1, raw)), "old or native " + raw);
        }
        for (String slot : List.of("real_b", "shiny")) {
            assertNull(WildlifeMorphs.skinPalette("minecraft_parrot", slot));
        }
    }

    @Test void onlyTheRedBlueHostCanCarryGreenTips() {
        var species = "minecraft_parrot";
        var mark = FieldMarks.get(species, "real_a");
        assertEquals("red_blue", mark.host());
        assertFalse(mark.lore());
        assertEquals("https://parrots.org/encyclopedia/scarlet-macaw/", mark.reference());
        assertEquals(1, ShinyCharm.generatedChoice(species, new UUID(0x7123, 9), false));
        assertEquals(0, ShinyCharm.generatedChoice(species, new UUID(0x7123, 11), false));
        var marked = saved(1, 5);
        var other = marked.copy();
        for (int id : new int[]{1, 2, 3, 4, -1, 5}) {
            other.putInt("Variant", id);
            assertEquals(1, ShoulderCoats.mask(marked, other));
            assertEquals(4, ShoulderCoats.mask(other, marked));
        }
        other.remove("Variant");
        assertEquals(0, ShoulderCoats.mask(other, other));
        other.putString("Variant", "red_blue");
        assertEquals(0, ShoulderCoats.mask(other, other));
        marked.remove("UUID");
        assertEquals(5, ShoulderCoats.mask(marked, marked));
    }

    @Test void fieldEncodingKeepsTwoIndependentBitsPerShoulder() {
        // All four transport values must round-trip. Only slot one has a drawing.
        for (int left = 0; left < 4; left++) {
            for (int right = 0; right < 4; right++) {
                byte mask = ShoulderCoats.mask(saved(0, 4 + left), saved(1, 4 + right));
                assertEquals(left | (right << 2), mask);
                assertEquals(left, ShoulderCoats.result(mask, true));
                assertEquals(right, ShoulderCoats.result(mask, false));
                assertEquals(left == ShinyCharm.SHINY, ShoulderCoats.shiny(mask, true));
                assertEquals(right == ShinyCharm.SHINY, ShoulderCoats.shiny(mask, false));
            }
        }
        var foreign = saved(0, 7);
        foreign.putString("id", "other:perching_bird");
        assertEquals(0, ShoulderCoats.mask(foreign, foreign));
        assertEquals(12, ShoulderCoats.mask(foreign, saved(1, 7)));
    }
}
