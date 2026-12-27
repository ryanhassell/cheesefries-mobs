package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Shared ground checks for wildlife sites. */
public final class WildlifeGround {
    private WildlifeGround() {}

    /** A resting animal keeps cracking the lid. Three air cells below it mean a fall of at least four. */
    public static boolean brittleDrop(BlockGetter level,BlockPos feet,BlockState floor) {
        return floor.is(Blocks.BRITTLE_ICE)&&level.getBlockState(feet.below(2)).isAir()
                &&level.getBlockState(feet.below(3)).isAir()&&level.getBlockState(feet.below(4)).isAir();
    }

    /** Grass blocks are outside the dirt tag. Keep the tag for other soils supplied by worldgen. */
    public static boolean dirtOrGrass(BlockState state) {
        return state.is(BlockTags.DIRT)||state.is(Blocks.GRASS_BLOCK);
    }
}
