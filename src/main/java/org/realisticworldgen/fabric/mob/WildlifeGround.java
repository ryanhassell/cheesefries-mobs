package org.realisticworldgen.fabric.mob;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Shared ground checks for wildlife sites. */
public final class WildlifeGround {
    private WildlifeGround() {}

    /** Grass blocks are outside the dirt tag. Keep the tag for other soils supplied by worldgen. */
    public static boolean dirtOrGrass(BlockState state) {
        return state.is(BlockTags.DIRT)||state.is(Blocks.GRASS_BLOCK);
    }
}
