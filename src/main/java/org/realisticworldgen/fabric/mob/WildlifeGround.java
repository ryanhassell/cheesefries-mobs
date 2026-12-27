package org.realisticworldgen.fabric.mob;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.realisticworldgen.fabric.PowderSnowLayerBlock;
import org.realisticworldgen.fabric.SnowloggedVegetationBlock;

/** Shared ground checks for wildlife sites. */
public final class WildlifeGround {
    private WildlifeGround() {}

    /** A resting animal keeps cracking the lid. Three air cells below it mean a fall of at least four. */
    public static boolean brittleDrop(BlockGetter level,BlockPos feet,BlockState floor) {
        return floor.is(Blocks.BRITTLE_ICE)&&level.getBlockState(feet.below(2)).isAir()
                &&level.getBlockState(feet.below(3)).isAir()&&level.getBlockState(feet.below(4)).isAir();
    }

    /** A newborn starts inside a drift at ground level, even if it can walk on top of powder. */
    public static boolean freezingPowder(BlockState state) {
        return PowderSnowLayerBlock.freezes(state)||SnowloggedVegetationBlock.powderFreezes(state);
    }

    /** Grass blocks are outside the dirt tag. Keep the tag for other soils supplied by worldgen. */
    public static boolean dirtOrGrass(BlockState state) {
        return state.is(BlockTags.DIRT)||state.is(Blocks.GRASS_BLOCK);
    }
}
