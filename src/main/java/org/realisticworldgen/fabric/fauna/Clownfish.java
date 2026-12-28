package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import net.minecraft.world.item.DyeColor;

/** An ordinary extension of the native orange and white Kob only. */
final class Clownfish {
    // These attachment bytes are independent of the ordinal in the journal.
    static final byte NATIVE = 12, BAR = 13;

    private Clownfish() {}

    static boolean host(Entity animal) {
        return animal instanceof TropicalFish fish && fish.getType() == EntityTypes.TROPICAL_FISH && components(fish);
    }

    static boolean components(DataComponentGetter source) {
        return source.get(DataComponents.TROPICAL_FISH_PATTERN) == TropicalFish.Pattern.KOB
                && source.get(DataComponents.TROPICAL_FISH_BASE_COLOR) == DyeColor.ORANGE
                && source.get(DataComponents.TROPICAL_FISH_PATTERN_COLOR) == DyeColor.WHITE;
    }

    static boolean known(Byte value) {
        return value != null && (value == NATIVE || value == BAR);
    }

    static byte decode(Byte value) {
        return (byte) (value != null && value == BAR ? 1 : 0);
    }
}
