package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

/** The only trace a burrower leaves is one patch of dirt that grass can reclaim. */
public final class BurrowSoil {
    private BurrowSoil() {}

    /** Called at the animal's feet once per dig. A disabled griefing rule still allows the dust. */
    public static boolean dig(ServerLevel level,BlockPos cell) {
        if(!level.hasChunkAt(cell)||!level.getBlockState(cell).isAir())return false;
        BlockPos ground=cell.below();
        var before=level.getBlockState(ground);
        if(!before.is(Blocks.GRASS_BLOCK)&&!before.is(Blocks.DIRT))return false;
        var dirt=Blocks.DIRT.defaultBlockState();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,dirt),
                cell.getX()+.5,cell.getY()+.06,cell.getZ()+.5,6,.14,.05,.14,.035);
        return before.is(Blocks.GRASS_BLOCK)&&level.getGameRules().get(GameRules.MOB_GRIEFING)
                &&level.setBlock(ground,dirt,Block.UPDATE_ALL);
    }
}
