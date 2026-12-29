package org.realisticworldgen.fabric.fauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
        return dig(level,cell,BurrowSpoil.SHALLOW);
    }

    static boolean dig(ServerLevel level,BlockPos cell,int layers) {
        if(!level.hasChunkAt(cell)||!level.getBlockState(cell).isAir())return false;
        BlockPos ground=cell.below();
        var before=level.getBlockState(ground);
        if(!before.is(Blocks.GRASS_BLOCK)&&!before.is(Blocks.DIRT))return false;
        var dirt=Blocks.DIRT.defaultBlockState();
        boolean allowed=level.getGameRules().get(GameRules.MOB_GRIEFING);
        var spoil=BurrowSpoil.sample(level,ground,Direction.UP,allowed?layers:BurrowSpoil.SHALLOW);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,dirt),
                cell.getX()+.5,cell.getY()+.06,cell.getZ()+.5,spoil==null?6:3,.14,.05,.14,.035);
        if(spoil!=null)spoil.scatter(level,3);
        return before.is(Blocks.GRASS_BLOCK)&&allowed
                &&level.setBlock(ground,dirt,Block.UPDATE_ALL);
    }
}
