package org.realisticworldgen.fabric.fauna;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShoulderCoatsTests {
    private static CompoundTag parrot(long low) {
        var tag = new CompoundTag();
        tag.putString("id", "minecraft:parrot");
        tag.store("UUID", UUIDUtil.CODEC, new UUID(1L << 32, Long.MIN_VALUE + low));
        return tag;
    }

    @Test void persistedResultOverridesNaturalRollIncludingSavedMiss() {
        var ordinary = parrot(0);
        var rare = parrot(1);
        assertEquals(2, ShoulderCoats.mask(ordinary, rare));
        assertEquals(3, ShoulderCoats.mask(rare, rare));
        assertEquals(0, ShoulderCoats.mask(ordinary, new CompoundTag()));
        var promoted = new CompoundTag();
        promoted.putByte(ShinyCharm.COAT_KEY, ShinyCharm.SHINY);
        ordinary.put(AttachmentTarget.NBT_ATTACHMENT_KEY, promoted);
        var miss = new CompoundTag();
        miss.putByte(ShinyCharm.COAT_KEY, (byte) 2);
        rare.put(AttachmentTarget.NBT_ATTACHMENT_KEY, miss);
        byte mask = ShoulderCoats.mask(ordinary, rare);
        assertTrue(ShoulderCoats.shiny(mask, true));
        assertFalse(ShoulderCoats.shiny(mask, false));
        ordinary.putString("id", "other:perching_bird");
        assertEquals(0, ShoulderCoats.mask(ordinary, rare));
    }
}
